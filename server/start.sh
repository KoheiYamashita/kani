#!/bin/sh
# Start Kani server
# Unset CLAUDECODE to allow Agent SDK child processes
unset CLAUDECODE
cd "$(dirname "$0")"
exec node dist/index.js "$@"
