#!/usr/bin/env bash
# Replay pre-recorded observations; this script never provides the app a position.
set -euo pipefail
cd "${1:?usage: replay-galileo.sh directory-with-rinex-and-itrf2020}"

rtklib=${RTKLIB_BIN:-rnx2rtkp}
observation=WTZR00DEU_R_20240010000_01D_30S_MO.rnx
navigation=BRDC00IGS_R_20240010000_01D_MN.rnx
reference=ITRF2020_GNSS.SSC.txt
for input in "$observation" "$navigation" "$reference"; do
    test -r "$input" || { printf 'Missing input: %s\n' "$input" >&2; exit 1; }
done

cat > openway-galileo.conf <<'CONFIG'
pos1-posmode =single
pos1-frequency =l1
pos1-elmask =15
pos1-ionoopt =off
pos1-tropopt =saas
pos1-navsys =8
CONFIG

# RINEX 3 navigation records begin with a system letter and two-digit PRN.
# Remove Galileo ephemerides but preserve other records for a negative control.
awk '
    !headerEnded { print; if (/END OF HEADER/) headerEnded = 1; next }
    /^[A-Z][0-9][0-9] / { keep = substr($0, 1, 1) != "E" }
    keep
' "$navigation" > openway-no-galileo.rnx

replay() {
    "$rtklib" -k openway-galileo.conf -ts 2024/01/01 12:00:00 -te 2024/01/01 12:59:30 \
        -e -t -y 2 -o "$1" "$observation" "$2" > "$1.log" 2>&1
}

replay openway-galileo.pos "$navigation"
replay openway-control.pos openway-no-galileo.rnx
if grep -q '^2024/' openway-control.pos; then
    echo "Invalid negative control: a fix was produced without Galileo ephemerides" >&2
    exit 1
fi

reported_observations=$(awk -F, '
    $1 == "$SAT" { if ($4 !~ /^E[0-9][0-9]$/) nonGalileo = 1; count++ }
    END { if (nonGalileo || !count) exit 1; print count }
' openway-galileo.pos.stat)
printf 'Galileo satellite records only: %s; negative control: no fixes\n' "$reported_observations"

# ITRF2020 station solution 3, DOMES 14201M010. Apply its linear velocity
# from epoch 2015.0 to the middle of the replay window (decimal year).
xyz=$(awk '
    $1 == "14201M010" && $4 == "WTZR" && $11 == 3 {
        x = $5; y = $6; z = $7
        if (getline <= 0 || $1 != "14201M010") exit 1
        dt = 9 + (12.5 / 24) / 366
        printf "%.4f %.4f %.4f\n", x + dt*$2, y + dt*$3, z + dt*$4
        found = 1
    }
    END { if (!found) exit 1 }
' "$reference")
read -r x y z <<< "$xyz"

awk -v x="$x" -v y="$y" -v z="$z" -v observations="$reported_observations" '
    /^2024\// {
        if ($6 != 5) badMode = 1
        n++
        satellites += $7
        error = sqrt(($3-x)^2 + ($4-y)^2 + ($5-z)^2)
        sumSquares += error^2
        if (n == 1 || error < min) min = error
        if (error > max) max = error
    }
    END {
        if (n != 120 || badMode || satellites != observations) exit 1
        printf "Station reference (m): %.4f %.4f %.4f\n", x, y, z
        printf "Fixes: %d/120; ECEF 3D differences (m): RMS %.2f; min %.2f; max %.2f\n", n, sqrt(sumSquares/n), min, max
    }
' openway-galileo.pos
