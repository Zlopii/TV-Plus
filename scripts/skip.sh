#!/bin/bash
# TV-Plus · Built by Zlopii
# The newest original that has already failed to build three times (one report and two comments); the robot leaves it alone.
gh issue list --state open --limit 100 --json title,comments -q '.[] | select((.comments|length)>=2) | .title' | sed -nE 's/^Version ([0-9.]+) needs manual work$/\1/p' | sort -V | tail -1
