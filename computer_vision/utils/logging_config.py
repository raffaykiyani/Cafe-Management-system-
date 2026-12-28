import logging
from logging.handlers import RotatingFileHandler
from pathlib import Path


def setup_logging(level_name: str = "INFO", log_dir: str | Path = "logs") -> logging.Logger:
    """Configure console + rotating file logging for the CV service."""
    level = getattr(logging, level_name.upper(), logging.INFO)
    log_path = Path(log_dir)
    log_path.mkdir(parents=True, exist_ok=True)

    root = logging.getLogger("cafe_cv")
    root.setLevel(level)
    if root.handlers:
        return root

    formatter = logging.Formatter(
        "%(asctime)s | %(levelname)-8s | %(name)s | %(message)s",
        datefmt="%Y-%m-%d %H:%M:%S",
    )

    console_handler = logging.StreamHandler()
    console_handler.setLevel(level)
    console_handler.setFormatter(formatter)

    file_handler = RotatingFileHandler(
        log_path / "computer_vision.log",
        maxBytes=2 * 1024 * 1024,
        backupCount=3,
        encoding="utf-8",
    )
    file_handler.setLevel(level)
    file_handler.setFormatter(formatter)

    root.addHandler(console_handler)
    root.addHandler(file_handler)
    return root
