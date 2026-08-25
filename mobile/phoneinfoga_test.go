package mobile

import (
	"encoding/json"
	"sync"
	"testing"

	"github.com/stretchr/testify/assert"
)

func TestIsWellFormed(t *testing.T) {
	assert.True(t, IsWellFormed("+33 6 12 34 56 78"))
	assert.False(t, IsWellFormed("not-a-number"))
	// Digits-only is all this check asks for.
	assert.True(t, IsWellFormed("0000"))
}

func TestIsValid(t *testing.T) {
	assert.True(t, IsValid("+33 6 12 34 56 78"))
	assert.True(t, IsValid("+1 202 555 0148"))
	// Well-formed but not a real allocatable number.
	assert.False(t, IsValid("0000"))
	assert.False(t, IsValid("not-a-number"))
}

func TestParse(t *testing.T) {
	t.Run("valid number", func(t *testing.T) {
		got, err := Parse("+33 6 12 34 56 78")
		assert.NoError(t, err)

		var info NumberInfo
		assert.NoError(t, json.Unmarshal([]byte(got), &info))
		assert.True(t, info.Valid)
		assert.Equal(t, "+33612345678", info.E164)
		assert.Equal(t, int32(33), info.CountryCode)
		assert.Equal(t, "FR", info.Country)
	})

	t.Run("invalid number", func(t *testing.T) {
		_, err := Parse("invalid")
		assert.Error(t, err)
	})
}

func TestListScanners(t *testing.T) {
	t.Run("returns every scanner by default", func(t *testing.T) {
		got, err := ListScanners("")
		assert.NoError(t, err)

		var scanners []ScannerInfo
		assert.NoError(t, json.Unmarshal([]byte(got), &scanners))
		assert.Len(t, scanners, 5)

		names := map[string]bool{}
		for _, s := range scanners {
			names[s.Name] = true
			assert.NotEmpty(t, s.Description)
		}
		assert.True(t, names["local"])
		assert.True(t, names["numverify"])
		assert.True(t, names["googlesearch"])
		assert.True(t, names["ovh"])
		assert.True(t, names["googlecse"])
	})

	t.Run("honours disabledScanners", func(t *testing.T) {
		got, err := ListScanners(`{"disabledScanners":["ovh","googlecse"]}`)
		assert.NoError(t, err)

		var scanners []ScannerInfo
		assert.NoError(t, json.Unmarshal([]byte(got), &scanners))
		assert.Len(t, scanners, 3)
		for _, s := range scanners {
			assert.NotEqual(t, "ovh", s.Name)
			assert.NotEqual(t, "googlecse", s.Name)
		}
	})

	t.Run("rejects malformed options", func(t *testing.T) {
		_, err := ListScanners("{not json")
		assert.Error(t, err)
	})
}

// TestScanOffline exercises the scanners that never touch the network, so the
// test stays hermetic.
func TestScanOffline(t *testing.T) {
	got, err := Scan("+33 6 12 34 56 78", `{"disabledScanners":["numverify","ovh","googlecse"]}`)
	assert.NoError(t, err)

	var report ScanReport
	assert.NoError(t, json.Unmarshal([]byte(got), &report))

	assert.True(t, report.Number.Valid)
	assert.Equal(t, "+33612345678", report.Number.E164)
	assert.Contains(t, report.Results, "local")
	assert.Contains(t, report.Results, "googlesearch")
	assert.Empty(t, report.Errors)

	var local struct {
		E164    string `json:"e164"`
		Country string `json:"country"`
	}
	assert.NoError(t, json.Unmarshal(report.Results["local"], &local))
	assert.Equal(t, "+33612345678", local.E164)
	assert.Equal(t, "FR", local.Country)
}

func TestScanReportsSkippedScanners(t *testing.T) {
	// numverify has no API key configured here, so it must be reported as
	// skipped rather than as an error.
	got, err := Scan("+33 6 12 34 56 78", `{"disabledScanners":["ovh","googlecse","googlesearch"]}`)
	assert.NoError(t, err)

	var report ScanReport
	assert.NoError(t, json.Unmarshal([]byte(got), &report))
	assert.Contains(t, report.Skipped, "numverify")
	assert.NotContains(t, report.Errors, "numverify")
}

func TestScanInvalidNumber(t *testing.T) {
	_, err := Scan("invalid", "")
	assert.Error(t, err)
}

type recordingCallback struct {
	mu       sync.Mutex
	started  []string
	results  map[string]string
	errors   map[string]string
	skipped  map[string]string
	report   string
	failure  string
	complete bool
}

func newRecordingCallback() *recordingCallback {
	return &recordingCallback{
		results: map[string]string{},
		errors:  map[string]string{},
		skipped: map[string]string{},
	}
}

func (c *recordingCallback) OnScannerStarted(name string) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.started = append(c.started, name)
}

func (c *recordingCallback) OnScannerResult(name, resultJSON string) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.results[name] = resultJSON
}

func (c *recordingCallback) OnScannerError(name, message string) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.errors[name] = message
}

func (c *recordingCallback) OnScannerSkipped(name, reason string) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.skipped[name] = reason
}

func (c *recordingCallback) OnComplete(reportJSON string) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.report = reportJSON
	c.complete = true
}

func (c *recordingCallback) OnFailure(message string) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.failure = message
}

func TestScanWithCallback(t *testing.T) {
	t.Run("streams scanner outcomes", func(t *testing.T) {
		cb := newRecordingCallback()
		ScanWithCallback("+33 6 12 34 56 78", `{"disabledScanners":["ovh","googlecse"]}`, cb)

		assert.True(t, cb.complete)
		assert.Empty(t, cb.failure)
		assert.Len(t, cb.started, 3)
		assert.Contains(t, cb.results, "local")
		assert.Contains(t, cb.results, "googlesearch")
		assert.Contains(t, cb.skipped, "numverify")

		var report ScanReport
		assert.NoError(t, json.Unmarshal([]byte(cb.report), &report))
		assert.Equal(t, "+33612345678", report.Number.E164)
	})

	t.Run("reports a failure for an invalid number", func(t *testing.T) {
		cb := newRecordingCallback()
		ScanWithCallback("invalid", "", cb)

		assert.False(t, cb.complete)
		assert.NotEmpty(t, cb.failure)
	})

	t.Run("tolerates a nil callback", func(t *testing.T) {
		assert.NotPanics(t, func() {
			ScanWithCallback("+33 6 12 34 56 78", "", nil)
		})
	})
}

func TestOptionsToScannerOptions(t *testing.T) {
	opts := &Options{NumverifyAPIKey: "key", GoogleCSECx: "cx"}
	got := opts.toScannerOptions()

	assert.Equal(t, "key", got["NUMVERIFY_API_KEY"])
	assert.Equal(t, "cx", got["GOOGLECSE_CX"])
	// Empty values are omitted so the env fallback still applies.
	_, ok := got["GOOGLE_API_KEY"]
	assert.False(t, ok)
}
