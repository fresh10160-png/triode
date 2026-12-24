#!/bin/sh
# SPDX-License-Identifier: MPL-2.0
# TRIODE's tests: the engine measured against theory, the whole app in fm1-base's simulator, and the update path against
# the package (./build.sh first). Screenshots and logs in app/build/tests/.
#   tests/run_tests.sh
set -u
cd "$(dirname "$0")/.."
CC="${CC:-cc}"
PY="${PYTHON:-python3}"
B=app/build
OUT=$B/tests
FAIL=0
mkdir -p "$OUT/behave" "$OUT/look"
run() {
    name="$1"; shift
    if "$@" > "$OUT/$name.log" 2>&1; then
        echo "  ok   $name"
    else
        echo "  FAIL $name (see $OUT/$name.log)"
        tail -15 "$OUT/$name.log" | sed 's/^/       /'
        FAIL=1
    fi
}
run engine sh -c "$CC -O2 -w -DPLAT_HOST -Ibase/include -Iapp/dsp -o $OUT/engine_test tests/engine_test.c app/dsp/*.c -lm && $OUT/engine_test"
# the update loader's screen: what it says and when, the keys and the tubes, on a model of the panel
run update-screen sh -c "$CC -Wall -Wno-unused-function -fsanitize=address,undefined -Ibase/bsp/loader -Iapp/loader -o $OUT/ldr_screen_test tests/ldr_screen_test.c && $OUT/ldr_screen_test"
run every-sound sh -c "$CC -O1 -g -w -DPLAT_HOST -Ibase/include -Iapp/dsp -fsanitize=address,undefined -fno-sanitize=shift -o $OUT/render tests/render.c app/dsp/*.c -lm && $OUT/render osc && $OUT/render fx"
if [ -f $B/triode.fwsc ]; then
    run ota-entry sh -c "$CC -w -o $OUT/ota_test base/tests/ota_test.c && $OUT/ota_test $B/triode.fwsc"
    run update-loader sh -c "head -c 100000 $B/triode.bin > $OUT/old_app.bin && \
        $PY base/tools/fm1pkg_make.py $OUT/old_app.bin $B/loader/ota.bin $OUT/old.fwsc >/dev/null && \
        $CC -w -o $OUT/ldr_test base/tests/ldr_test.c && $OUT/ldr_test $OUT/old.fwsc $B/triode.fwsc"
else
    echo "  skip update path (no $B/triode.fwsc: ./build.sh)"
fi
run host-build sh build.sh --host
run behave $B/host/triode_host tests/behave.txt "$OUT/behave"
exit $FAIL
