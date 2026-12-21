#!/usr/bin/env sh
set -eu

BOOTSTRAP="${KAFKA_BOOTSTRAP_SERVERS:-localhost:29092}"
DLQ="${DLQ_TOPIC:-order.events.dlq}"
TARGET="${TARGET_TOPIC:-order.events}"

echo "Replaying $DLQ to $TARGET"
kafka-console-consumer --bootstrap-server "$BOOTSTRAP" \
  --topic "$DLQ" --from-beginning --timeout-ms 5000 |
kafka-console-producer --bootstrap-server "$BOOTSTRAP" --topic "$TARGET"
