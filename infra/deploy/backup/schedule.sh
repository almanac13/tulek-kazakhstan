#!/bin/sh
# Копия при запуске, если свежей нет, затем каждую ночь в 21:30 UTC (02:30 по Казахстану).
# Завершение контейнера не должно ждать конца sleep.
trap 'exit 0' TERM INT
run() { backup || echo "ОШИБКА: копия не создана" >&2; }

backup-check || run
while :; do
  now=$(date -u +%s)
  next=$((now - now % 86400 + 21 * 3600 + 30 * 60))
  [ "$next" -gt "$now" ] || next=$((next + 86400))
  sleep $((next - now)) &
  wait $!
  run
done
