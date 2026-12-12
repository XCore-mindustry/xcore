"""File handling shared by protocol writers."""

from dataclasses import dataclass
from pathlib import Path


@dataclass(frozen=True, slots=True)
class GeneratedFile:
    path: Path
    content: str


def write_outputs(outputs: tuple[GeneratedFile, ...]) -> tuple[Path, ...]:
    for output in outputs:
        output.path.parent.mkdir(parents=True, exist_ok=True)
        output.path.write_text(output.content, encoding="utf-8")
    return tuple(output.path for output in outputs)


def check_outputs(outputs: tuple[GeneratedFile, ...]) -> tuple[Path, ...]:
    return tuple(
        output.path
        for output in outputs
        if not output.path.exists() or output.path.read_text(encoding="utf-8") != output.content
    )
