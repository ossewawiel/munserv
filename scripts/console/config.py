"""Project configuration for the factory console.

Everything project-specific comes from scripts/console/project.yaml. Missing keys fall back to
sane defaults so the console still runs (with empty-state sections) against a repo that has not
written one yet. See scripts/console/README.md for the full key reference and how to install the
console into another project.
"""
from __future__ import annotations

import os
import subprocess
from pathlib import Path

import yaml


def repo_root() -> Path:
    """The console's own repository root, resolved via git rather than a fixed path depth so the
    package keeps working if it is copied to another project at a different nesting."""
    script_dir = Path(__file__).resolve().parent
    try:
        out = subprocess.run(["git", "rev-parse", "--show-toplevel"], cwd=script_dir, text=True,
                              capture_output=True)
        if out.returncode == 0:
            return Path(out.stdout.strip())
    except OSError:
        pass
    return script_dir.parent.parent


ROOT = repo_root()
CONSOLE_DIR = ROOT / "scripts" / "console"


def load_yaml(path: Path):
    return yaml.safe_load(path.read_text(encoding="utf-8")) if path.exists() else None


class Config:
    """Thin accessor over project.yaml with defaults; re-read on every access so an edited
    project.yaml takes effect without restarting the server."""

    def __init__(self, console_dir: Path = CONSOLE_DIR, root: Path = ROOT):
        self.console_dir = console_dir
        self.root = root

    def _raw(self) -> dict:
        return load_yaml(self.console_dir / "project.yaml") or {}

    @property
    def name(self) -> str:
        return self._raw().get("name") or self.root.name

    @property
    def repo(self) -> str | None:
        return self._raw().get("repo")

    @property
    def port(self) -> int:
        return int(self._raw().get("port", 3999))

    @property
    def accent(self) -> str:
        return self._raw().get("accent", "#2f6fed")

    @property
    def checkout_dir_name(self) -> str:
        return self._raw().get("checkout_dir", f"{self.name}-console")

    @property
    def checkout_dir(self) -> Path:
        return self.root.parent / self.checkout_dir_name

    @property
    def legacy_checkout_dir(self) -> Path:
        """The checkout directory name used before a project renamed `checkout_dir` (e.g. the old
        eyeball dashboard's `<name>-eyeball`). Reused in place of creating a second worktree when
        it already exists and the configured one does not -- see gitops.resolve_checkout_dir."""
        return self.root.parent / f"{self.name}-eyeball"

    @property
    def handoff_glob(self) -> str:
        return self._raw().get("handoff_glob", "specs/features")

    @property
    def story_label_prefix(self) -> str:
        return self._raw().get("story_label_prefix", "story:")

    @property
    def eyeball_merged_days(self) -> int:
        return int(self._raw().get("eyeball_merged_days", 14))

    @property
    def domain_language(self) -> Path:
        return self.root / self._raw().get("domain_language", "domain/language.yaml")

    @property
    def requirements_dir(self) -> Path:
        return self.root / self._raw().get("requirements_dir", "specs/requirements")

    @property
    def adr_dir(self) -> Path:
        return self.root / self._raw().get("adr_dir", "specs/architecture/decisions")

    @property
    def registry_dir(self) -> Path:
        return self.root / self._raw().get("registry_dir", "design/registry")

    @property
    def canvases_dir(self) -> Path:
        return self.root / self._raw().get("canvases_dir", "design/canvases")

    @property
    def tokens_path(self) -> Path:
        return self.root / self._raw().get("tokens", "design/tokens/color.tokens.json")

    @property
    def local_files(self) -> list[str]:
        """Paths (relative to the repo root) of untracked, machine-local config a fresh checkout
        never has -- a tool-version pin (mise/asdf) or a local override file -- copied in from the
        main repo on checkout and before Prepare/Start so the checkout under test behaves like the
        tester's own working copy instead of failing with e.g. `mise ERROR No version is set for
        shim: flutter`. See gitops.copy_local_files."""
        return self._raw().get("local_files") or [
            "mise.local.toml",
            ".tool-versions",
            ".mise.toml",
            "backend/src/main/resources/application-local.yml",
            "web/.env",
            "mobile/android/app/google-services.json",
        ]

    @property
    def telemetry_dir(self) -> Path:
        return self.root / self._raw().get("telemetry_dir", "infrastructure/telemetry/data")

    @property
    def changelog(self) -> Path:
        return self.root / self._raw().get("changelog", "CHANGELOG.md")

    @property
    def remote(self) -> dict:
        """Remote eyeball settings (see remote.py): `enabled`, `bind` (the address the console
        listens on when enabled), `token_file` (where the access token lives; default under the XDG
        state dir) and `ports` (name -> port exposed to the LAN: web, backend, console), `swagger_path`,
        `ensure_services` (what ensure starts, in order) and `close_after_hours` (how long they wait
        for the person, see closing.py)."""
        raw = self._raw().get("remote") or {}
        state_home = Path(os.environ.get("XDG_STATE_HOME") or Path.home() / ".local" / "state")
        return {
            "enabled": bool(raw.get("enabled", False)),
            "bind": raw.get("bind", "0.0.0.0"),
            "token_file": Path(raw["token_file"]).expanduser() if raw.get("token_file")
            else state_home / f"{self.name}-console" / "token",
            "ports": raw.get("ports") or {"web": 3000, "backend": 8080, "console": self.port},
            "swagger_path": raw.get("swagger_path", "/swagger-ui.html"),
            "ensure_services": raw.get("ensure_services") or ["db", "photo-store", "backend", "web"],
            "close_after_hours": float(raw.get("close_after_hours", 12)),
        }

    @property
    def showcase(self) -> dict:
        """Showcase stack settings (see showcase.py): the worktree directory name, its database,
        the two ports, the PostgreSQL admin connection used to create that database, the photo
        bucket that a reset empties, the mail page's password file, and the file with the
        name that the showcase has on the VPN."""
        raw = self._raw().get("showcase") or {}
        return {
            "checkout_dir": self.root.parent / raw.get("checkout_dir", f"{self.name}-demo"),
            "database": raw.get("database", f"{self.name}_demo"),
            "backend_port": int(raw.get("backend_port", 8090)),
            "web_port": int(raw.get("web_port", 4000)),
            "db_host": raw.get("db_host", "localhost"),
            "db_port": int(raw.get("db_port", 5436)),
            "db_user": raw.get("db_user", self.name),
            "db_password": raw.get("db_password", ""),
            "mail_auth_file": Path(raw.get("mail_auth_file", f"~/.config/{self.name}/mailpit-demo.auth")).expanduser(),
            "public_host_file": Path(raw.get("public_host_file", f"~/.config/{self.name}/showcase-host")).expanduser(),
            "photo_bucket": raw.get("photo_bucket", f"{self.name}-demo"),
            "photo_container": raw.get("photo_container", f"{self.name}-photos"),
        }

    @property
    def links(self) -> dict:
        return self._raw().get("links") or {}

    @property
    def sections(self) -> dict:
        """Section id -> enabled. Any section not listed defaults to enabled."""
        return self._raw().get("sections") or {}

    def section_enabled(self, section_id: str) -> bool:
        return bool(self.sections.get(section_id, True))

    @property
    def services_config(self) -> dict:
        return load_yaml(self.console_dir / "services.yaml") or {}

    @property
    def accounts_config(self) -> dict:
        return load_yaml(self.console_dir / "accounts.yaml") or {}

    @property
    def smoke_config(self) -> list:
        return load_yaml(self.console_dir / "smoke.yaml") or []


CONFIG = Config()
