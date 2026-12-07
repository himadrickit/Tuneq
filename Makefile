# Tuneq — build entrypoints
# Secrets live in .env (see .env.example); Makefile loads and exports them.

-include .env
export

GRADLE ?= gradle
KEYTOOL ?= keytool
JAR ?= jar
APP_DEBUG_APK = app/build/outputs/apk/debug/app-debug.apk
APP_RELEASE_APK = app/build/outputs/apk/release/app-release.apk

# Defaults if .env missing (make keystore will create .env from example)
TUNEQ_KEYSTORE ?= tuneq.jks
TUNEQ_KEYSTORE_PASSWORD ?= changeit
TUNEQ_KEY_ALIAS ?= tuneq
TUNEQ_KEY_PASSWORD ?= $(TUNEQ_KEYSTORE_PASSWORD)

.PHONY: help shell env keystore sdk-check build debug release signed install test lint clean apk zip bump

help: ## Show this help
	@grep -E '^[a-zA-Z_-]+:.*?## ' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*?## "}; {printf "  \033[36m%-18s\033[0m %s\n", $$1, $$2}'

shell: ## Enter nix dev shell
	nix develop

env: ## Create .env from .env.example if missing
	@test -f .env || cp .env.example .env
	@echo ".env ready (edit passwords before release)"

sdk-check: ## Fail fast if java / SDK missing
	@command -v java >/dev/null || { echo "java not found — run: nix develop"; exit 1; }
	@echo "java: $$(java -version 2>&1 | head -1)"
	@if [ -z "$$ANDROID_HOME" ] && [ ! -f local.properties ]; then \
	  echo "ANDROID_HOME not set — run: nix develop"; exit 1; \
	fi
	@echo "ANDROID_HOME=$${ANDROID_HOME:- (local.properties)}"

build: sdk-check ## assembleDebug
	$(GRADLE) :app:assembleDebug

debug: build ## Build debug APK

keystore: env ## Create release keystore if missing; verify password matches .env
	@if [ ! -f "$(TUNEQ_KEYSTORE)" ]; then \
	  $(KEYTOOL) -genkeypair -v \
	    -keystore "$(TUNEQ_KEYSTORE)" \
	    -alias "$(TUNEQ_KEY_ALIAS)" \
	    -keyalg RSA -keysize 2048 -validity 10000 \
	    -storepass "$(TUNEQ_KEYSTORE_PASSWORD)" \
	    -keypass "$(TUNEQ_KEY_PASSWORD)" \
	    -dname "CN=Tuneq, OU=Tuneq, O=Tuneq, L=Dhaka, C=BD"; \
	  echo "created $(TUNEQ_KEYSTORE)"; \
	fi
	@if $(KEYTOOL) -list -keystore "$(TUNEQ_KEYSTORE)" \
	    -storepass "$(TUNEQ_KEYSTORE_PASSWORD)" >/dev/null 2>&1; then \
	  echo "keystore OK: $(TUNEQ_KEYSTORE) (alias $(TUNEQ_KEY_ALIAS))"; \
	else \
	  echo "ERROR: password in .env does not match $(TUNEQ_KEYSTORE)"; \
	  echo "  Fix TUNEQ_KEYSTORE_PASSWORD in .env, OR"; \
	  echo "  rm $(TUNEQ_KEYSTORE) && make keystore   # regenerate (invalidates old signatures)"; \
	  exit 1; \
	fi

signed: keystore sdk-check ## Release APK signed with .env keystore
	$(GRADLE) :app:assembleRelease
	@test -f $(APP_RELEASE_APK) || { echo "missing $(APP_RELEASE_APK)"; exit 1; }
	@echo "=== signed release ==="
	@ls -la $(APP_RELEASE_APK)
	@sha256sum $(APP_RELEASE_APK)

release: signed ## Alias for signed release

bump: ## +1 Delta version (versionName = Delta N; installs over previous)
	@python3 -c "import re,pathlib;p=pathlib.Path('version.properties');t=p.read_text();m=re.search(r'VERSION_CODE=(\d+)',t);c=int(m.group(1))+1;p.write_text(re.sub(r'VERSION_CODE=\d+','VERSION_CODE='+str(c),t));print('Delta',c)"

install: build ## Debug build + install
	$(GRADLE) :app:installDebug

test: ## Unit tests
	$(GRADLE) :core:eq:test :app:testDebugUnitTest

lint: ## Android lint
	$(GRADLE) :app:lintDebug

clean: ## Remove build outputs
	$(GRADLE) clean 2>/dev/null || true
	rm -rf app/build core/*/build build .gradle

apk: build ## Print debug APK path + sha256
	@test -f $(APP_DEBUG_APK) || { echo "missing $(APP_DEBUG_APK)"; exit 1; }
	@ls -la $(APP_DEBUG_APK)
	@sha256sum $(APP_DEBUG_APK)

zip: ## Zip as tuneq.zip → tuneq/... (no build artifacts, no .env/keystore)
	@rm -f ../tuneq.zip
	@cd .. && zip -r -q tuneq.zip tuneq \
	  -x 'tuneq/*/build/*' -x 'tuneq/.gradle/*' -x 'tuneq/build/*' \
	  -x 'tuneq/local.properties' -x 'tuneq/.env' -x 'tuneq/*.jks' \
	  -x 'tuneq/*.keystore' -x '*.iml' -x 'tuneq/.idea/*' \
	  -x 'tuneq/.DS_Store'
	@ls -la ../tuneq.zip
	@sha256sum ../tuneq.zip
	@unzip -l ../tuneq.zip | head -8
