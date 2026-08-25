// Package mobile exposes PhoneInfoga's scanning engine through a small,
// gomobile-compatible surface so it can be bound into an Android (or iOS)
// application.
//
// gomobile only supports a restricted set of types across the language
// boundary (strings, numbers, bools, []byte, error, and interfaces/structs
// declared in the bound package). Everything structured is therefore
// exchanged as JSON strings.
//
// Build the Android archive with:
//
//	gomobile bind -target=android -o phoneinfoga.aar ./mobile
package mobile

import (
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"strconv"
	"sync"

	"github.com/sundowndev/phoneinfoga/v2/lib/filter"
	"github.com/sundowndev/phoneinfoga/v2/lib/number"
	"github.com/sundowndev/phoneinfoga/v2/lib/remote"
)

// Version is overridden at build time with
// -ldflags="-X github.com/sundowndev/phoneinfoga/v2/mobile.Version=vX.Y.Z".
var Version = "dev"

// Options is the JSON payload accepted by Scan and ScanWithCallback.
//
//	{
//	  "numverifyApiKey": "...",
//	  "googleApiKey": "...",
//	  "googleCseCx": "...",
//	  "googleCseMaxResults": 10,
//	  "disabledScanners": ["googlecse"]
//	}
type Options struct {
	NumverifyAPIKey     string   `json:"numverifyApiKey"`
	GoogleAPIKey        string   `json:"googleApiKey"`
	GoogleCSECx         string   `json:"googleCseCx"`
	GoogleCSEMaxResults int      `json:"googleCseMaxResults"`
	DisabledScanners    []string `json:"disabledScanners"`
}

// NumberInfo mirrors lib/number.Number in a JSON-friendly shape.
type NumberInfo struct {
	Valid         bool   `json:"valid"`
	RawLocal      string `json:"rawLocal"`
	Local         string `json:"local"`
	E164          string `json:"e164"`
	International string `json:"international"`
	CountryCode   int32  `json:"countryCode"`
	Country       string `json:"country"`
	Carrier       string `json:"carrier"`
}

// ScannerInfo describes a single scanner available to the engine.
type ScannerInfo struct {
	Name        string `json:"name"`
	Description string `json:"description"`
}

// ScanReport is the full result of a scan.
type ScanReport struct {
	Number  NumberInfo                 `json:"number"`
	Results map[string]json.RawMessage `json:"results"`
	Errors  map[string]string          `json:"errors"`
	Skipped map[string]string          `json:"skipped"`
}

// ScanCallback receives scanner outcomes as they complete. Implement it in
// Kotlin/Java to stream results into the UI instead of waiting for the whole
// scan to finish.
//
// Callbacks are invoked from Go goroutines, so implementations must not touch
// the Android UI directly — hop to the main thread first.
type ScanCallback interface {
	// OnScannerStarted fires just before a scanner runs.
	OnScannerStarted(name string)
	// OnScannerResult delivers a scanner's payload as a JSON object.
	OnScannerResult(name string, resultJSON string)
	// OnScannerError reports a scanner that ran and failed.
	OnScannerError(name string, message string)
	// OnScannerSkipped reports a scanner that declined to run, e.g. because
	// its API key is missing or the country is unsupported.
	OnScannerSkipped(name string, reason string)
	// OnComplete delivers the aggregated ScanReport as JSON.
	OnComplete(reportJSON string)
	// OnFailure reports a scan that could not start at all.
	OnFailure(message string)
}

// GetVersion returns the version this binding was built from.
func GetVersion() string { return Version }

// IsWellFormed reports whether the input looks like a phone number at all,
// i.e. it contains only digits once separators are stripped. This is the cheap
// syntactic check PhoneInfoga uses to reject junk input before parsing; it says
// nothing about whether the number actually exists.
func IsWellFormed(input string) bool { return number.IsValid(input) }

// IsValid reports whether the input parses into a number that libphonenumber
// considers valid for its country. Use it to gate the scan button. It performs
// no network access.
func IsValid(input string) bool {
	n, err := number.NewNumber(input)
	if err != nil {
		return false
	}
	return n.Valid
}

// Parse validates and normalises a phone number, returning a NumberInfo as
// JSON. It performs no network access.
func Parse(input string) (string, error) {
	n, err := number.NewNumber(input)
	if err != nil {
		return "", fmt.Errorf("invalid phone number: %w", err)
	}
	return marshal(toNumberInfo(n))
}

// ListScanners returns the scanners the engine can run, as a JSON array of
// ScannerInfo. The optionsJSON argument may be empty.
func ListScanners(optionsJSON string) (string, error) {
	opts, err := parseOptions(optionsJSON)
	if err != nil {
		return "", err
	}

	lib := newLibrary(opts)
	infos := make([]ScannerInfo, 0, len(lib.GetAllScanners()))
	for _, s := range lib.GetAllScanners() {
		infos = append(infos, ScannerInfo{Name: s.Name(), Description: s.Description()})
	}
	return marshal(infos)
}

// Scan runs every enabled scanner against the given number and blocks until
// all of them finish, returning a ScanReport as JSON. Call it off the main
// thread — it performs network I/O.
func Scan(input string, optionsJSON string) (string, error) {
	report, err := runScan(input, optionsJSON, nil)
	if err != nil {
		return "", err
	}
	return marshal(report)
}

// ScanWithCallback runs a scan and reports each scanner's outcome through cb
// as it completes, then delivers the aggregated report. It blocks until the
// scan finishes; run it on a background thread.
func ScanWithCallback(input string, optionsJSON string, cb ScanCallback) {
	if cb == nil {
		return
	}

	report, err := runScan(input, optionsJSON, cb)
	if err != nil {
		cb.OnFailure(err.Error())
		return
	}

	payload, err := marshal(report)
	if err != nil {
		cb.OnFailure(err.Error())
		return
	}
	cb.OnComplete(payload)
}

// runScan drives the scanners individually rather than using
// remote.Library.Scan so that per-scanner progress can be reported.
func runScan(input string, optionsJSON string, cb ScanCallback) (*ScanReport, error) {
	opts, err := parseOptions(optionsJSON)
	if err != nil {
		return nil, err
	}

	n, err := number.NewNumber(input)
	if err != nil {
		return nil, fmt.Errorf("invalid phone number: %w", err)
	}

	lib := newLibrary(opts)
	scannerOpts := opts.toScannerOptions()

	report := &ScanReport{
		Number:  toNumberInfo(n),
		Results: map[string]json.RawMessage{},
		Errors:  map[string]string{},
		Skipped: map[string]string{},
	}

	var mu sync.Mutex
	var wg sync.WaitGroup

	for _, s := range lib.GetAllScanners() {
		wg.Add(1)

		go func(s remote.Scanner) {
			defer wg.Done()
			defer func() {
				// A misbehaving scanner (or plugin) must not take the app down.
				if r := recover(); r != nil {
					mu.Lock()
					report.Errors[s.Name()] = fmt.Sprintf("scanner panicked: %v", r)
					mu.Unlock()
					if cb != nil {
						cb.OnScannerError(s.Name(), fmt.Sprintf("scanner panicked: %v", r))
					}
				}
			}()

			if cb != nil {
				cb.OnScannerStarted(s.Name())
			}

			if err := s.DryRun(*n, scannerOpts); err != nil {
				mu.Lock()
				report.Skipped[s.Name()] = err.Error()
				mu.Unlock()
				if cb != nil {
					cb.OnScannerSkipped(s.Name(), err.Error())
				}
				return
			}

			data, err := s.Run(*n, scannerOpts)
			if err != nil {
				mu.Lock()
				report.Errors[s.Name()] = err.Error()
				mu.Unlock()
				if cb != nil {
					cb.OnScannerError(s.Name(), err.Error())
				}
				return
			}
			if data == nil {
				return
			}

			raw, err := json.Marshal(data)
			if err != nil {
				mu.Lock()
				report.Errors[s.Name()] = err.Error()
				mu.Unlock()
				if cb != nil {
					cb.OnScannerError(s.Name(), err.Error())
				}
				return
			}

			mu.Lock()
			report.Results[s.Name()] = raw
			mu.Unlock()
			if cb != nil {
				cb.OnScannerResult(s.Name(), string(raw))
			}
		}(s)
	}

	wg.Wait()

	return report, nil
}

func newLibrary(opts *Options) *remote.Library {
	// GOOGLECSE_MAX_RESULTS is read from the environment when the scanner is
	// constructed, so it has to be set before InitScanners runs.
	if opts.GoogleCSEMaxResults > 0 {
		_ = os.Setenv("GOOGLECSE_MAX_RESULTS", strconv.Itoa(opts.GoogleCSEMaxResults))
	}

	f := filter.NewEngine()
	f.AddRule(opts.DisabledScanners...)

	lib := remote.NewLibrary(f)
	remote.InitScanners(lib)
	return lib
}

func parseOptions(optionsJSON string) (*Options, error) {
	opts := &Options{}
	if optionsJSON == "" {
		return opts, nil
	}
	if err := json.Unmarshal([]byte(optionsJSON), opts); err != nil {
		return nil, errors.New("invalid options payload: " + err.Error())
	}
	return opts, nil
}

// toScannerOptions maps the caller-supplied credentials onto the keys the
// scanners look up. Empty values are omitted so that remote.ScannerOptions
// falls back to the process environment.
func (o *Options) toScannerOptions() remote.ScannerOptions {
	out := remote.ScannerOptions{}
	for k, v := range map[string]string{
		"NUMVERIFY_API_KEY": o.NumverifyAPIKey,
		"GOOGLE_API_KEY":    o.GoogleAPIKey,
		"GOOGLECSE_CX":      o.GoogleCSECx,
	} {
		if v != "" {
			out[k] = v
		}
	}
	return out
}

func toNumberInfo(n *number.Number) NumberInfo {
	return NumberInfo{
		Valid:         n.Valid,
		RawLocal:      n.RawLocal,
		Local:         n.Local,
		E164:          n.E164,
		International: n.International,
		CountryCode:   n.CountryCode,
		Country:       n.Country,
		Carrier:       n.Carrier,
	}
}

func marshal(v interface{}) (string, error) {
	b, err := json.Marshal(v)
	if err != nil {
		return "", err
	}
	return string(b), nil
}
