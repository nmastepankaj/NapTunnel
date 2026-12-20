#!/usr/bin/env bash
set -euo pipefail

echo "==> Installing Docker Engine & Compose plugin on Ubuntu..."
sudo apt-get update -y
sudo apt-get install -y ca-certificates curl gnupg iptables-persistent

if ! command -v docker >/dev/null 2>&1; then
    curl -fsSL https://get.docker.com | sudo sh
    sudo usermod -aG docker "$USER"
    echo "==> Docker installed. Log out and back in (or run 'newgrp docker') to use docker without sudo."
fi

echo "==> Opening TCP 80, TCP 443, and UDP 443 in OCI Ubuntu iptables..."
for rule in \
    "-p tcp --dport 80 -j ACCEPT" \
    "-p tcp --dport 443 -j ACCEPT" \
    "-p udp --dport 443 -j ACCEPT"
do
    if ! sudo iptables -C INPUT -m state --state NEW $rule 2>/dev/null; then
        sudo iptables -I INPUT 6 -m state --state NEW $rule
    fi
done

sudo netfilter-persistent save

echo "==> Firewall rules saved. Verify OCI VCN Security List also allows TCP 80, TCP 443, and UDP 443."
