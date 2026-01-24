#!/bin/bash
set -e # Exit immediately if a command exits with a non-zero status.

# --- Configuration ---
SDK_INSTALL_DIR="$HOME/android-sdk"
CMDLINE_TOOLS_URL="https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip" # Version verified for recent builds
ANDROID_API_LEVEL="platforms;android-36"
BUILD_TOOLS_VERSION="build-tools;36.0.0"
PLATFORM_TOOLS="platform-tools"

echo ">>> Starting Android SDK Installation for API 36..."

# 1. Install Prerequisites (Java JDK & Unzip)
# Android command-line tools require Java. We install JDK 17 (standard for recent Android tools).
echo ">>> Checking/Installing dependencies..."
if ! command -v java &> /dev/null; then
    echo "    Java not found. Installing OpenJDK 17..."
    if [ "$EUID" -ne 0 ]; then
        sudo apt-get update && sudo apt-get install -y openjdk-17-jdk unzip
    else
        apt-get update && apt-get install -y openjdk-17-jdk unzip
    fi
else
    echo "    Java is already installed."
fi

# 2. Setup Directory Structure
# The structure MUST be: $ANDROID_HOME/cmdline-tools/latest/bin
if [ -d "$SDK_INSTALL_DIR" ]; then
    echo ">>> SDK directory $SDK_INSTALL_DIR already exists."
else
    echo ">>> Creating SDK directory at $SDK_INSTALL_DIR..."
    mkdir -p "$SDK_INSTALL_DIR/cmdline-tools"
fi

# 3. Download and Install Command Line Tools
if [ -f "$SDK_INSTALL_DIR/cmdline-tools/latest/bin/sdkmanager" ]; then
    echo ">>> cmdline-tools already present. Skipping download."
else
    echo ">>> Downloading Android Command Line Tools..."
    wget -q --show-progress -O cmdline-tools.zip "$CMDLINE_TOOLS_URL"

    echo ">>> Extracting..."
    unzip -q cmdline-tools.zip

    # Move to the specific folder structure required by sdkmanager
    # Unzip creates a 'cmdline-tools' folder. We need to rename/move it to 'latest'.
    mkdir -p "$SDK_INSTALL_DIR/cmdline-tools/latest"
    mv cmdline-tools/* "$SDK_INSTALL_DIR/cmdline-tools/latest/" 2>/dev/null || true
    rm -rf cmdline-tools cmdline-tools.zip

    echo ">>> Command Line Tools installed."
fi

# 4. Set Environment Variables
# We export them for this script execution and append to .bashrc for persistence.
export ANDROID_HOME="$SDK_INSTALL_DIR"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"

echo ">>> Updating .bashrc..."
if ! grep -q "ANDROID_HOME" ~/.bashrc; then
    echo "" >> ~/.bashrc
    echo "# Android SDK" >> ~/.bashrc
    echo "export ANDROID_HOME=$SDK_INSTALL_DIR" >> ~/.bashrc
    echo "export PATH=\$ANDROID_HOME/cmdline-tools/latest/bin:\$ANDROID_HOME/platform-tools:\$PATH" >> ~/.bashrc
    echo ">>> Environment variables added to .bashrc."
else
    echo ">>> .bashrc already contains ANDROID_HOME."
fi

# 5. Install SDK Packages (API 36)
echo ">>> Accepting Licenses..."
yes | sdkmanager --licenses > /dev/null 2>&1

echo ">>> Installing Target Packages: $ANDROID_API_LEVEL, $BUILD_TOOLS_VERSION..."
# We install platform-tools, the specific API platform, and build tools.
sdkmanager "$PLATFORM_TOOLS" "$ANDROID_API_LEVEL" "$BUILD_TOOLS_VERSION"

echo "-----------------------------------------------------------------------"
echo "SUCCESS! Android SDK for API 36 installed."
echo "Location: $SDK_INSTALL_DIR"
echo ""
echo "IMPORTANT: Run the following command to refresh your current shell:"
echo "source ~/.bashrc"
echo "-----------------------------------------------------------------------"