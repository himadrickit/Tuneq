{
  description = "Tuneq — Material You system equalizer (Kotlin + Compose)";

  # git+https avoids the unauthenticated GitHub API (rate-limits `github:` inputs)
  inputs.nixpkgs.url = "git+https://github.com/NixOS/nixpkgs?ref=nixos-unstable&shallow=1";

  outputs = { self, nixpkgs }:
    let
      # Android toolchain is Linux-oriented; darwin can still eval but SDK paths differ
      systems = [ "x86_64-linux" "aarch64-linux" ];
      forAllSystems = nixpkgs.lib.genAttrs systems;

      mk = system:
        let
          pkgs = import nixpkgs {
            inherit system;
            config = {
              allowUnfree = true;
              android_sdk.accept_license = true;
            };
          };
          jdk = pkgs.jdk17;
          gradle = pkgs.gradle;

          androidSdk = pkgs.androidenv.composeAndroidPackages {
            platformVersions = [ "35" ];
            buildToolsVersions = [ "35.0.0" ];
            abiVersions = [ "arm64-v8a" "armeabi-v7a" ];
            includeSources = false;
            includeSystemImages = false;
          };

          # nixpkgs renamed android-sdk → androidsdk (no hyphen)
          androidSdkPath = "${androidSdk.androidsdk}/libexec/android-sdk";
        in
        { inherit pkgs jdk gradle androidSdk androidSdkPath; };
    in
    {
      devShells = forAllSystems (system:
        let
          m = mk system;
        in
        {
          default = m.pkgs.mkShell {
            name = "tuneq";

            packages = [
              m.jdk
              m.gradle
              m.androidSdk.androidsdk
              m.pkgs.kotlin
              m.pkgs.ktlint
              m.pkgs.google-java-format
              m.pkgs.python3
              m.pkgs.apktool
            ];

            JAVA_HOME = "${m.jdk}";
            ANDROID_HOME = m.androidSdkPath;
            ANDROID_SDK_ROOT = m.androidSdkPath;

            shellHook = ''
              echo "Tuneq dev shell"
              echo "  JAVA_HOME=$JAVA_HOME"
              echo "  ANDROID_HOME=$ANDROID_HOME"
              echo
              echo "  make build | make install | make test"
              echo
              # locate SDK root across androidenv layout variants
              SDK=""
              for c in \
                "$ANDROID_HOME" \
                "$ANDROID_HOME/libexec/android-sdk" \
                "${m.androidSdk.androidsdk}/libexec/android-sdk" \
                "${m.androidSdk.androidsdk}/share/android-sdk" \
                "${m.androidSdk.androidsdk}"; do
                if [ -n "$c" ] && [ -d "$c/platforms" ]; then SDK="$c"; break; fi
              done
              if [ -z "$SDK" ]; then
                echo "WARNING: could not locate Android SDK (platforms/ missing)"
                SDK="$ANDROID_HOME"
              fi
              ANDROID_HOME="$SDK"
              ANDROID_SDK_ROOT="$SDK"
              export ANDROID_HOME ANDROID_SDK_ROOT
              printf 'sdk.dir=%s\n' "$SDK" > local.properties
              echo "  local.properties -> $SDK"
            '';
          };
        });

      packages = forAllSystems (system:
        let
          m = mk system;
        in
        {
          default = m.pkgs.stdenv.mkDerivation {
            pname = "tuneq-debug";
            version = "0.1.0";
            src = ./.;
            nativeBuildInputs = [ m.jdk m.gradle m.androidSdk.androidsdk ];
            buildPhase = ''
              export JAVA_HOME=${m.jdk}
              export ANDROID_HOME=${m.androidSdkPath}
              export ANDROID_SDK_ROOT=${m.androidSdkPath}
              printf 'sdk.dir=%s\n' "$ANDROID_HOME" > local.properties
              gradle --no-daemon :app:assembleDebug
            '';
            installPhase = ''
              mkdir -p $out
              cp app/build/outputs/apk/debug/app-debug.apk $out/tuneq-debug.apk
            '';
          };
        });
    };
}
