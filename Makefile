# Rules Ninja: engine adaptors
S ?=            # optional Maven settings file:  make test S="-s path/to/settings.xml"
MVN = mvn $(S)

.PHONY: help build test install check version minor release hooks clean
help:
	@echo "make build|test|install   Maven lifecycle"
	@echo "make check                fail if any file disagrees with VERSION"
	@echo "make version              sync VERSION into POMs and Markdown"
	@echo "make minor                new feature: bump the second number"
	@echo "make release V=1.0.0      the first production release (changes the first number)"
	@echo "make hooks                install the pre-commit hook that counts commits"

build:   ; $(MVN) -q -DskipTests package
test:    ; $(MVN) -q test
install: check ; $(MVN) -q install
check:   ; python3 scripts/version.py check && python3 scripts/check-markdown.py
version: ; python3 scripts/version.py sync
minor:   ; python3 scripts/version.py minor
release: ; python3 scripts/version.py release $(V)
hooks:   ; git config core.hooksPath .githooks && echo "pre-commit hook installed"
clean:   ; $(MVN) -q clean
