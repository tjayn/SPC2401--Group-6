# Project documentation assets

The supplied checklist calls for:

- `report.pdf` and its editable source, `report.md`
- `class-diagram.png`
- `perf-graphs/throughput.png`
- `perf-graphs/latency.png`

Generate or refresh the PDF and PNG files from the repository root:

```powershell
python scripts\generate-docs.py
```

On Linux/macOS, run `python3 scripts/generate-docs.py`.

The generator reads the class layout described by the project and the actual
benchmark rows in `evidence/perf.csv`; it does not invent performance data.
Generate fresh measurements first with `scripts\generate-evidence.cmd` on
Windows or `bash scripts/generate-evidence.sh` on Linux/macOS.

The plotting/PDF generator requires Python 3.10+ and Matplotlib. If Matplotlib
is not installed, install the optional documentation dependency with:

```powershell
python -m pip install -r requirements-docs.txt
```

The report deliberately marks the JUnit suite as unverified when Maven has not
been run, and keeps unknown team names and registration numbers as placeholders.
