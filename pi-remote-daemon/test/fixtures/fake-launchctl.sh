#!/bin/bash
exec node "$(dirname "$0")/fake-launchctl.ts" "$@"
