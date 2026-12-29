"""Confronta esportazioni BentuMetru e giudizi indipendenti. Solo libreria standard."""
import csv
import sys
from collections import Counter, defaultdict
from datetime import datetime
from pathlib import Path
from statistics import mean

COLORS = ("RED", "ORANGE", "YELLOW", "GREEN")


def metrics(pairs):
    """Kappa a pesi lineari, falsi verdi e denominatore dei verdi previsti."""
    n = len(pairs)
    observed = sum(abs(a - b) for a, b in pairs)
    predicted = Counter(a for a, _ in pairs)
    actual = Counter(b for _, b in pairs)
    expected = sum(abs(a - b) * pa * pb for a, pa in predicted.items() for b, pb in actual.items())
    kappa = 1 - n * observed / expected if expected else None
    return kappa, pairs.count((3, 0)), predicted[3]


def instant(value):
    dt = datetime.fromisoformat(value.replace("Z", "+00:00"))
    if dt.utcoffset() is None:
        raise ValueError(f"Fuso orario assente in {value}")
    return dt


def read(path):
    with path.open(encoding="utf-8-sig", newline="") as src:
        return list(csv.DictReader(src))


def evaluate(path):
    obs = read(path)
    if not obs:
        raise ValueError("Mancano osservazioni. Nessun risultato calcolato.")
    forecasts, seen = {}, set()
    groups = defaultdict(list)
    errors = defaultdict(list)
    splits = defaultdict(set)
    for record in obs:
        file = record["file"]
        if file not in forecasts:
            forecasts[file] = {instant(r["hour_utc"]): r for r in read(path.parent / file)}
        hour = instant(record["hour_utc"])
        sample = forecasts[file][hour]
        split = record["split"]
        if split not in ("train", "test"):
            raise ValueError("Usare train o test")
        key = (record["site"], hour, file)
        if key in seen:
            raise ValueError(f"Duplicato {key}")
        seen.add(key)
        for field in ("site", "season"):
            if not record[field]:
                raise ValueError(f"Manca {field}")
            splits[split].add((field, record[field]))
        lead = (hour - instant(sample["download_utc"])).total_seconds() / 3600
        if not 0 <= lead <= 72:
            raise ValueError("Usare solo previsioni scaricate prima dell’intervallo")
        actual = COLORS.index(record["judgment"])
        for method in ("wind_only", "v2"):
            groups[split, sample.get("version", "dev"), method].append((COLORS.index(sample[method]), actual))
        for field in ("wind_kn", "gust_kn", "wave_m"):
            measured = record["observed_" + field]
            if measured:
                direction = sample["dir_deg"]
                sector = int((float(direction) + 22.5) // 45) % 8 if direction else None
                bearing = ("N", "NE", "E", "SE", "S", "SO", "O", "NO")[sector] if sector is not None else "?"
                errors[split, field, int(lead), bearing].append(abs(float(measured) - float(sample[field])))
    if splits["train"] & splits["test"]:
        raise ValueError("Località o stagione condivisa tra taratura e verifica")
    for group, pairs in sorted(groups.items()):
        kappa, false_green, greens = metrics(pairs)
        score = f"{kappa:.3f}" if kappa is not None else "n.d."
        print(*group, f"n={len(pairs)} kappa={score} verdi giudicati rossi={false_green}/{greens}")
    for group, values in sorted(errors.items()):
        print(*group, f"n={len(values)} errore assoluto medio={mean(values):.3f}")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("Uso: python3 tools/validate.py osservazioni.csv")
    try:
        evaluate(Path(sys.argv[1]))
    except (OSError, KeyError, ValueError) as error:
        sys.exit(f"Verifica i dati. {error}")
