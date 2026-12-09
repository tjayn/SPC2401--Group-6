#!/usr/bin/env python3
"""Generate the PDF report and PNG diagrams/plots from project sources and evidence."""

from __future__ import annotations

import csv
import math
import re
import textwrap
from datetime import datetime
from pathlib import Path

import matplotlib

matplotlib.use("Agg")

import matplotlib.pyplot as plt
from matplotlib.backends.backend_pdf import PdfPages
from matplotlib.patches import FancyArrowPatch, FancyBboxPatch


ROOT = Path(__file__).resolve().parents[1]
DOCS = ROOT / "docs"
PERF_CSV = ROOT / "evidence" / "perf.csv"
REPORT_SOURCE = DOCS / "report.md"
EXPECTED_THREADS = {1, 2, 4, 8, 16}
EXPECTED_MODES = {"local", "rmi"}


def load_performance_data() -> list[dict[str, object]]:
    if not PERF_CSV.is_file():
        raise FileNotFoundError(
            f"{PERF_CSV} is missing; generate runtime evidence before generating docs."
        )

    required = {
        "mode",
        "threads",
        "operations",
        "elapsed_ms",
        "throughput_ops_per_sec",
        "mean_latency_us",
        "p50_latency_us",
        "p95_latency_us",
        "p99_latency_us",
    }
    with PERF_CSV.open(newline="", encoding="utf-8") as csv_file:
        reader = csv.DictReader(csv_file)
        if not reader.fieldnames or not required.issubset(reader.fieldnames):
            raise ValueError(f"{PERF_CSV} does not have the expected benchmark columns.")

        rows: list[dict[str, object]] = []
        for line_number, row in enumerate(reader, start=2):
            try:
                parsed: dict[str, object] = {
                    "mode": row["mode"],
                    "threads": int(row["threads"]),
                    "operations": int(row["operations"]),
                    "elapsed_ms": float(row["elapsed_ms"]),
                    "throughput_ops_per_sec": float(row["throughput_ops_per_sec"]),
                    "mean_latency_us": float(row["mean_latency_us"]),
                    "p50_latency_us": float(row["p50_latency_us"]),
                    "p95_latency_us": float(row["p95_latency_us"]),
                    "p99_latency_us": float(row["p99_latency_us"]),
                }
            except (TypeError, ValueError) as error:
                raise ValueError(
                    f"Invalid benchmark value on {PERF_CSV} line {line_number}."
                ) from error

            numeric_values = [
                value for key, value in parsed.items() if key not in {"mode", "threads"}
            ]
            if any(not math.isfinite(float(value)) for value in numeric_values):
                raise ValueError(f"Non-finite benchmark value on line {line_number}.")
            rows.append(parsed)

    if not rows:
        raise ValueError(f"{PERF_CSV} contains no benchmark rows.")
    if {str(row["mode"]) for row in rows} != EXPECTED_MODES:
        raise ValueError("Benchmark data must contain both local and rmi modes.")
    for mode in EXPECTED_MODES:
        mode_threads = {
            int(row["threads"]) for row in rows if str(row["mode"]) == mode
        }
        if mode_threads != EXPECTED_THREADS:
            raise ValueError(
                f"Benchmark mode '{mode}' must contain thread counts 1, 2, 4, 8, and 16."
            )
    if any(
        float(row["elapsed_ms"]) <= 0
        or float(row["throughput_ops_per_sec"]) <= 0
        or float(row["mean_latency_us"]) <= 0
        for row in rows
    ):
        raise ValueError("Benchmark timing and throughput values must be positive.")
    return rows


def generate_class_diagram() -> None:
    figure, axis = plt.subplots(figsize=(13, 7.5))
    figure.patch.set_facecolor("#f8fafc")
    axis.set_facecolor("#f8fafc")
    axis.set_xlim(0, 1)
    axis.set_ylim(0, 1)
    axis.axis("off")
    axis.set_title(
        "KYUCampusGrade Java RMI class overview",
        fontsize=18,
        fontweight="bold",
        color="#152238",
        pad=18,
    )

    package_boxes = {
        "common": (0.04, 0.18, 0.29, 0.68, "#e8f1fb"),
        "server": (0.37, 0.18, 0.29, 0.68, "#e9f6ef"),
        "client": (0.70, 0.18, 0.26, 0.68, "#fff3df"),
    }
    package_text = {
        "common": [
            ("<<interface>> GradeService", True),
            ("submitMark / getMark / publishMarks", False),
            ("subscribe / renew / unsubscribe", False),
            ("<<interface>> StudentListener", True),
            ("markPublished(unitCode)", False),
            ("MarkRecord (Serializable)", True),
            ("InvalidMarkException", False),
            ("UnknownStudentException", False),
            ("Config", False),
        ],
        "server": [
            ("GradeServer", True),
            ("creates registry; binds service", False),
            ("GradeServiceImpl implements GradeService", True),
            ("MarkStore", False),
            ("DedupeCache (request ID + TTL)", False),
            ("SubscriptionRegistry (leases)", False),
            ("Subscription (listener + expiry)", False),
            ("fixed notification executor", False),
        ],
        "client": [
            ("LecturerClient", True),
            ("StudentClient", True),
            ("Retry (same request ID)", False),
            ("StudentListenerImpl", True),
            ("implements StudentListener", False),
            ("exports callback object", False),
        ],
    }
    for package, (x, y, width, height, color) in package_boxes.items():
        box = FancyBboxPatch(
            (x, y),
            width,
            height,
            boxstyle="round,pad=0.012,rounding_size=0.015",
            linewidth=1.2,
            edgecolor="#60758a",
            facecolor=color,
        )
        axis.add_patch(box)
        axis.text(
            x + 0.018,
            y + height - 0.045,
            f"ke.kyu.grade.{package}",
            fontsize=12,
            fontweight="bold",
            color="#152238",
            va="top",
        )
        text_y = y + height - 0.105
        for label, emphasized in package_text[package]:
            axis.text(
                x + 0.018,
                text_y,
                label,
                fontsize=9.0 if len(label) < 38 else 7.8,
                fontweight="bold" if emphasized else "normal",
                color="#203247",
                va="top",
            )
            text_y -= 0.057 if len(label) < 38 else 0.049

    arrows = [
        ((0.70, 0.69), (0.66, 0.69), "RMI calls"),
        ((0.66, 0.42), (0.70, 0.42), "remote callback"),
    ]
    for start, end, label in arrows:
        arrow = FancyArrowPatch(
            start,
            end,
            arrowstyle="-|>",
            mutation_scale=14,
            linewidth=1.5,
            color="#375a7f",
            connectionstyle="arc3,rad=0.0",
        )
        axis.add_patch(arrow)
        axis.text(
            (start[0] + end[0]) / 2,
            (start[1] + end[1]) / 2 + 0.025,
            label,
            fontsize=8,
            color="#375a7f",
            ha="center",
        )
    axis.text(
        0.5,
        0.08,
        "The registry locates GradeService; the callback reference flows from "
        "StudentClient back to the server.",
        ha="center",
        fontsize=9,
        color="#44576b",
    )
    figure.savefig(DOCS / "class-diagram.png", dpi=180, bbox_inches="tight")
    plt.close(figure)


def generate_throughput_plot(rows: list[dict[str, object]]) -> None:
    figure, axes = plt.subplots(1, 2, figsize=(11.5, 5), sharex=True)
    figure.suptitle("Measured throughput by concurrency", fontsize=17, fontweight="bold")
    for axis, mode, title, color in zip(
        axes,
        ("local", "rmi"),
        ("Local service call", "RMI remote call"),
        ("#277da1", "#f3722c"),
    ):
        data = sorted(
            (row for row in rows if row["mode"] == mode),
            key=lambda row: int(row["threads"]),
        )
        threads = [int(row["threads"]) for row in data]
        throughput = [float(row["throughput_ops_per_sec"]) for row in data]
        axis.plot(threads, throughput, marker="o", linewidth=2.4, color=color)
        axis.set_title(title, fontsize=12)
        axis.set_xlabel("Worker threads")
        axis.set_ylabel("Operations per second")
        axis.set_xticks(sorted(EXPECTED_THREADS))
        axis.grid(True, linestyle="--", alpha=0.35)
        axis.set_ylim(bottom=0)
    figure.text(
        0.5,
        0.015,
        "Values are measured on this machine; rerun the evidence generator to refresh.",
        ha="center",
        fontsize=8.5,
        color="#526579",
    )
    figure.tight_layout(rect=(0, 0.05, 1, 0.92))
    figure.savefig(DOCS / "perf-graphs" / "throughput.png", dpi=180, bbox_inches="tight")
    plt.close(figure)


def generate_latency_plot(rows: list[dict[str, object]]) -> None:
    figure, axis = plt.subplots(figsize=(9, 5.5))
    figure.suptitle("Local and RMI read latency", fontsize=17, fontweight="bold")
    series = (
        ("local", "mean_latency_us", "Local mean", "#277da1", "-"),
        ("local", "p95_latency_us", "Local p95", "#277da1", "--"),
        ("rmi", "mean_latency_us", "RMI mean", "#f3722c", "-"),
        ("rmi", "p95_latency_us", "RMI p95", "#f3722c", "--"),
    )
    for mode, field, label, color, linestyle in series:
        data = sorted(
            (row for row in rows if row["mode"] == mode),
            key=lambda row: int(row["threads"]),
        )
        axis.plot(
            [int(row["threads"]) for row in data],
            [float(row[field]) for row in data],
            marker="o",
            linewidth=2,
            linestyle=linestyle,
            color=color,
            label=label,
        )
    axis.set_xlabel("Worker threads")
    axis.set_ylabel("Latency (microseconds, log scale)")
    axis.set_xticks(sorted(EXPECTED_THREADS))
    axis.set_yscale("log")
    axis.grid(True, which="both", linestyle="--", alpha=0.35)
    axis.legend(frameon=False, ncol=2)
    axis.text(
        0.01,
        -0.18,
        "Each point uses the corresponding row from evidence/perf.csv.",
        transform=axis.transAxes,
        fontsize=8.5,
        color="#526579",
    )
    figure.tight_layout(rect=(0, 0.04, 1, 0.92))
    figure.savefig(DOCS / "perf-graphs" / "latency.png", dpi=180, bbox_inches="tight")
    plt.close(figure)


def markdown_blocks(markdown: str) -> list[tuple[str, str]]:
    blocks: list[tuple[str, str]] = []
    paragraph: list[str] = []

    def flush_paragraph() -> None:
        if paragraph:
            blocks.append(("paragraph", " ".join(line.strip() for line in paragraph)))
            paragraph.clear()

    for raw_line in markdown.splitlines():
        line = raw_line.strip()
        if not line:
            flush_paragraph()
            continue
        if line.startswith("```"):
            flush_paragraph()
            continue
        if line.startswith("#"):
            flush_paragraph()
            level = len(line) - len(line.lstrip("#"))
            blocks.append((f"h{min(level, 3)}", line[level:].strip()))
        elif line.startswith("- "):
            flush_paragraph()
            blocks.append(("bullet", line[2:].strip()))
        elif re.match(r"^\d+\.\s", line):
            flush_paragraph()
            blocks.append(("numbered", re.sub(r"^\d+\.\s", "", line)))
        elif line.startswith("|") or line == "---":
            flush_paragraph()
        else:
            paragraph.append(line)
    flush_paragraph()
    return blocks


def clean_inline_markdown(text: str) -> str:
    text = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", text)
    return text.replace("`", "").replace("**", "").replace("*", "")


def generate_report_pdf() -> None:
    if not REPORT_SOURCE.is_file():
        raise FileNotFoundError(f"Report source not found: {REPORT_SOURCE}")
    blocks = markdown_blocks(REPORT_SOURCE.read_text(encoding="utf-8"))
    page_width, page_height = 8.27, 11.69
    output_path = DOCS / "report.pdf"
    page_number = 0
    figure = None
    axis = None
    cursor_y = 0.93

    def new_page() -> tuple[plt.Figure, plt.Axes, float]:
        page = plt.figure(figsize=(page_width, page_height), facecolor="white")
        page_axis = page.add_axes((0, 0, 1, 1))
        page_axis.axis("off")
        page_axis.text(
            0.08,
            0.965,
            "KYUCampusGrade | SPC2401",
            fontsize=8,
            color="#66788a",
            va="top",
        )
        return page, page_axis, 0.925

    with PdfPages(output_path) as pdf:
        for kind, raw_text in blocks:
            text = clean_inline_markdown(raw_text)
            if kind == "h1":
                font_size, weight, color, width, gap = 20, "bold", "#152238", 54, 0.022
            elif kind == "h2":
                font_size, weight, color, width, gap = 13, "bold", "#1f4e79", 86, 0.015
            elif kind == "h3":
                font_size, weight, color, width, gap = 11, "bold", "#2c5d83", 92, 0.012
            elif kind in {"bullet", "numbered"}:
                font_size, weight, color, width, gap = 9.2, "normal", "#263746", 100, 0.004
                prefix = "- " if kind == "bullet" else "1. "
                text = prefix + text
            else:
                font_size, weight, color, width, gap = 9.2, "normal", "#263746", 103, 0.006

            wrapped = textwrap.wrap(text, width=width) or [""]
            line_height = font_size * 1.35 / (72 * page_height)
            needed = len(wrapped) * line_height + gap
            if figure is None:
                figure, axis, cursor_y = new_page()
            if cursor_y - needed < 0.075:
                page_number += 1
                axis.text(
                    0.92,
                    0.035,
                    str(page_number),
                    fontsize=8,
                    color="#66788a",
                    ha="right",
                )
                pdf.savefig(figure, bbox_inches="tight")
                plt.close(figure)
                figure, axis, cursor_y = new_page()

            indent = 0.035 if kind in {"bullet", "numbered"} else 0
            for line in wrapped:
                axis.text(
                    0.08 + indent,
                    cursor_y,
                    line,
                    fontsize=font_size,
                    fontweight=weight,
                    color=color,
                    va="top",
                )
                cursor_y -= line_height
            cursor_y -= gap

        if figure is not None and axis is not None:
            page_number += 1
            axis.text(
                0.92,
                0.035,
                str(page_number),
                fontsize=8,
                color="#66788a",
                ha="right",
            )
            pdf.savefig(figure, bbox_inches="tight")
            plt.close(figure)


def main() -> None:
    DOCS.mkdir(parents=True, exist_ok=True)
    (DOCS / "perf-graphs").mkdir(parents=True, exist_ok=True)
    performance_rows = load_performance_data()
    generate_class_diagram()
    generate_throughput_plot(performance_rows)
    generate_latency_plot(performance_rows)
    generate_report_pdf()
    print(f"Generated documentation assets in {DOCS}")
    print("  report.pdf")
    print("  class-diagram.png")
    print("  perf-graphs/throughput.png")
    print("  perf-graphs/latency.png")


if __name__ == "__main__":
    main()
