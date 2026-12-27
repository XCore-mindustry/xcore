"""python3 -m unittest discover ops"""

import subprocess
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import releases


class ReleasesTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        patch = mock.patch.object(releases, "ROOT", self.root)
        patch.start()
        self.addCleanup(patch.stop)
        self.git("init", "-q")
        for component in releases.COMPONENTS.values():
            self.write(component.version_file, self.version_line(component, "1.0.0"))
        self.commit("Start")
        for name in releases.COMPONENTS:
            self.git("tag", f"{name}/v1.0.0")

    def git(self, *args):
        identity = ("-c", "user.name=t", "-c", "user.email=t@example.com", "-c", "commit.gpgsign=false")
        subprocess.run(["git", "-C", self.root, *identity, *args], check=True)

    def write(self, path, text):
        file = self.root / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(text)

    def commit(self, subject):
        self.git("add", "-A")
        self.git("commit", "-q", "-m", subject)

    @staticmethod
    def version_line(component, version):
        return f'{{"version": "{version}"}}' if component.pattern == releases.JSON else f'version = "{version}"\n'

    def bump(self, name, version):
        component = releases.COMPONENTS[name]
        self.write(component.version_file, self.version_line(component, version))

    def test_only_a_version_newer_than_every_tag_is_pending(self):
        self.assertEqual([], releases.pending())
        self.bump("xcore", "1.10.0")
        self.bump("tilelogger", "1.0.1")
        self.bump("flubundle", "0.9.0")
        self.bump("protocol", "1.1.0-SNAPSHOT")
        self.assertEqual(["xcore/v1.10.0", "tilelogger/v1.0.1"], releases.pending())
        self.git("tag", "xcore/v1.10.0")
        self.bump("xcore", "1.9.0")
        self.assertEqual(["tilelogger/v1.0.1"], releases.pending())

    def test_notes_are_the_changelog_section_of_that_version(self):
        self.write(
            "plugins/xcore/CHANGELOG.md",
            "# Changelog\n\n## [Unreleased]\n\n## [1.1.0] - 2026-12-27\n\n### Fixed\n- One.\n\n## [1.0.0] - 2026-12-24\n- Old.\n",
        )
        self.assertEqual(
            "### Fixed\n- One.\n\n"
            "[All changes since 1.0.0](https://github.com/XCore-mindustry/xcore/compare/xcore/v1.0.0...xcore/v1.1.0)",
            releases.notes("xcore", "1.1.0"),
        )

    def test_without_a_changelog_the_notes_are_the_commits_of_the_component(self):
        self.write("plugins/tilelogger/A.java", "1")
        self.commit("Faster rollback (#1)")
        self.write("web/a.ts", "1")
        self.commit("Something else (#2)")
        self.bump("tilelogger", "1.0.1")
        self.commit("Release TileLogger 1.0.1")
        self.assertEqual("- Faster rollback (#1)", releases.notes("tilelogger", "1.0.1").split("\n\n")[0])


class RepositoryTest(unittest.TestCase):
    def test_every_component_has_a_version(self):
        for name, component in releases.COMPONENTS.items():
            text = (releases.ROOT / component.version_file).read_text()
            self.assertRegex(text, releases.re.compile(component.pattern, releases.re.MULTILINE), name)


if __name__ == "__main__":
    unittest.main()
