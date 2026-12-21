# Homebrew formula for NapTunnel CLI.
# To enable `brew install nmastepankaj/tap/naptunnel`:
#   1. Create a public GitHub repo named `nmastepankaj/homebrew-tap` (SHA-1 default).
#   2. Copy this file to `Formula/naptunnel.rb` in that repo.
#   3. Update `version` and `sha256` values from `checksums.txt` in each GitHub Release.
class Naptunnel < Formula
  desc "Expose localhost to the world over automatic HTTPS tunnels"
  homepage "https://naptunnel.codingnap.com"
  version "0.2.0"

  on_macos do
    if Hardware::CPU.arm?
      url "https://github.com/nmastepankaj/NapTunnel/releases/download/v#{version}/naptunnel-darwin-arm64.tar.gz"
      sha256 "REPLACE_WITH_DARWIN_ARM64_SHA256"
    else
      url "https://github.com/nmastepankaj/NapTunnel/releases/download/v#{version}/naptunnel-darwin-amd64.tar.gz"
      sha256 "REPLACE_WITH_DARWIN_AMD64_SHA256"
    end
  end

  on_linux do
    url "https://github.com/nmastepankaj/NapTunnel/releases/download/v#{version}/naptunnel-linux-amd64.tar.gz"
    sha256 "REPLACE_WITH_LINUX_AMD64_SHA256"
  end

  def install
    bin.install "naptunnel"
  end

  test do
    assert_match "naptunnel", shell_output("#{bin}/naptunnel --version")
  end
end
