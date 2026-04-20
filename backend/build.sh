#!/bin/bash
set -e

cd "$(dirname "$0")"

echo "==> Building backend with Maven..."
mvn clean package -Dmaven.test.skip=true -q

echo "==> Done!"
