import os
import subprocess


def define_env(env):

    md_spec_version_string = ''
    """
    Start by attempting to read git describe --tags
    """
    if not md_spec_version_string:
        try:
            md_spec_version_string = subprocess.run(
                ['git', 'describe', '--tags'], capture_output=True, text=True, check=True
            ).stdout.strip()
        except Exception:
            md_spec_version_string = ''
    """
    If that fails then fall back on the CI_LATEST_TAG env var passed manually to the build environment
    """
    if not md_spec_version_string:
        try:
            md_spec_version_string = env.conf['extra']['local']['tag']
        except (KeyError, TypeError):
            md_spec_version_string = ''
    if not md_spec_version_string:
        md_spec_version_string = os.environ.get('CI_LATEST_TAG', '')
    """
    Finally fall back on something :/
    """
    if not md_spec_version_string:
        md_spec_version_string = 'latest'

    @env.macro
    def md_spec_version():
        return md_spec_version_string
