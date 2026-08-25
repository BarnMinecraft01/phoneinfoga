//go:build tools

// This file pins golang.org/x/mobile so that `gomobile bind` builds
// reproducibly. The bind runtime is not imported by any regular build; the
// generated Android bindings pull it in at bind time.
package mobile

import (
	_ "golang.org/x/mobile/bind"
)
