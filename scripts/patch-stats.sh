#!/usr/bin/env bash
# Report changed lines per patch and per file and compare them with patches/BUDGETS.
set -euo pipefail

# shellcheck disable=SC1091
source "$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)/common.sh"

[[ -f $BUDGETS_FILE ]] || fail "missing $BUDGETS_FILE"
shopt -s nullglob
patches=("$PATCH_DIR"/*.patch)
shopt -u nullglob
(( ${#patches[@]} > 0 )) || fail "no patches found in $PATCH_DIR"

declare -A range_first=()
declare -A range_last=()
declare -A range_topic=()
declare -A range_budget=()
declare -A range_total=()
ranges=()

while read -r first last topic budget _; do
    [[ -z ${first:-} || $first == \#* ]] && continue
    [[ $first =~ ^[0-9]{4}$ && $last =~ ^[0-9]{4}$ && $budget =~ ^[0-9]+$ ]] ||
        fail "invalid line in patches/BUDGETS: $first $last $topic $budget"
    key="$first-$last"
    ranges+=("$key")
    range_first[$key]=$first
    range_last[$key]=$last
    range_topic[$key]=$topic
    range_budget[$key]=$budget
    range_total[$key]=0
done <"$BUDGETS_FILE"

(( ${#ranges[@]} > 0 )) || fail "patches/BUDGETS contains no ranges"

overall=0
for patch in "${patches[@]}"; do
    name=$(basename -- "$patch")
    [[ $name =~ ^[0-9]{4}-[a-z0-9]+(-[a-z0-9]+)*\.patch$ ]] || fail "invalid patch name: $name"
    number=${name%%-*}

    range=
    for key in "${ranges[@]}"; do
        if ((10#$number >= 10#${range_first[$key]} && 10#$number <= 10#${range_last[$key]})); then
            range=$key
            break
        fi
    done
    [[ -n $range ]] || fail "$name: patch number is outside the ranges in patches/BUDGETS"

    say "$name [${range_topic[$range]}]"
    total=0
    while IFS=$'\t' read -r file added removed; do
        [[ -n $file ]] || continue
        changed=$((added + removed))
        total=$((total + changed))
        printf '      %s: %s changed lines (+%s/-%s)\n' "$file" "$changed" "$added" "$removed"
    done < <(awk '
        /^diff --git / {
            file = $4
            sub(/^b\//, "", file)
            if (!(file in seen)) {
                seen[file] = 1
                order[++count] = file
            }
            next
        }
        /^--- / { next }
        /^\+\+\+ / { next }
        /^\+/ { added[file]++; next }
        /^-/ { removed[file]++; next }
        END {
            for (i = 1; i <= count; i++) {
                file = order[i]
                printf "%s\t%d\t%d\n", file, added[file] + 0, removed[file] + 0
            }
        }
    ' "$patch")

    line_no=0
    while IFS= read -r line || [[ -n $line ]]; do
        line_no=$((line_no + 1))
        if [[ $line == +* && $line != '+++ '* ]]; then
            length=${#line}
            length=$((length - 1))
            if (( length > 160 )); then
                say "FAIL: patches/$name:$line_no has an added line of $length characters (max 160)"
                overall=1
            fi
        fi
    done <"$patch"

    budget=${range_budget[$range]}
    range_total[$range]=$(( ${range_total[$range]} + total ))
    if (( total <= budget )); then
        say "PASS: $name ($total/$budget changed lines)"
    else
        say "FAIL: $name ($total/$budget changed lines)"
        overall=1
    fi
done

say "==> budget sums"
for key in "${ranges[@]}"; do
    total=${range_total[$key]}
    budget=${range_budget[$key]}
    label="${range_topic[$key]} ${range_first[$key]}-${range_last[$key]}"
    if (( total <= budget )); then
        say "PASS: $label: $total/$budget changed lines"
    else
        say "FAIL: $label: $total/$budget changed lines"
        overall=1
    fi
done

(( overall == 0 )) || exit 1
say "==> all patch budgets within limits"
