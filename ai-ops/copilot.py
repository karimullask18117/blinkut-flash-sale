import argparse
import json
import re
import urllib.parse
import urllib.request
from datetime import datetime, timezone

PROM_URL = "http://localhost:9090"

def query_prom(promql):
    url = f"{PROM_URL}/api/v1/query?query={urllib.parse.quote(promql)}"
    with urllib.request.urlopen(url, timeout=5) as resp:
        return json.loads(resp.read().decode())

def explain(question, log_file=None, spike_at=None):
    print(f"Question: {question}")
    error_count = 0
    inventory_errors = 0
    timeout_errors = 0
    if log_file:
        try:
            with open(log_file, encoding="utf-8") as stream:
                lines = stream.readlines()
            selected = lines
            if spike_at:
                target = datetime.fromisoformat(spike_at.replace("Z", "+00:00"))
                selected = [
                    line for line in lines
                    if timestamp_near(line, target)
                ]
            error_count = sum("ERROR" in line or "WARN" in line for line in selected)
            inventory_errors = sum(
                "inventory" in line.lower() and ("failed" in line.lower() or "error" in line.lower())
                for line in selected
            )
            timeout_errors = sum("timeout" in line.lower() for line in selected)
            print(f"Log evidence ({len(selected)} lines): errors/warnings={error_count}, "
                  f"inventory failures={inventory_errors}, timeouts={timeout_errors}")
        except OSError as exc:
            print(f"Could not read log file {log_file}: {exc}")

    try:
        err = query_prom('rate(http_server_requests_seconds_count{status=~"5.."}[5m])')
        results = err.get("data", {}).get("result", [])
        print("5xx Error Rate Snapshot:", json.dumps(results, indent=2))
    except Exception as e:
        print(f"Could not reach Prometheus at {PROM_URL}: {e}")

    if inventory_errors:
        print("Likely cause: inventory confirm/release calls failed around the spike.")
    elif timeout_errors:
        print("Likely cause: payment or inventory calls timed out around the spike.")
    elif error_count:
        print("Likely cause: correlated checkout warnings/errors occurred around the spike.")
    else:
        print("No decisive log evidence found; inspect the correlationId around the spike.")


def timestamp_near(line, target):
    match = re.search(r"\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}", line)
    if not match:
        return True
    parsed = datetime.fromisoformat(match.group(0)).replace(tzinfo=timezone.utc)
    return abs((parsed - target).total_seconds()) <= 60

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("question", nargs="*", default=["Why did checkout errors spike at 20:03?"])
    parser.add_argument("--log-file")
    parser.add_argument("--spike-at")
    args = parser.parse_args()
    explain(" ".join(args.question), args.log_file, args.spike_at)
