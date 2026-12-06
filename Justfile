project-version := `git describe --tags`

#publish-maven-auth-options := "--user env:OSSRH_USERNAME --password env:OSSRH_PASSWORD --gpg-key $PGP_KEY_ID --gpg-option --pinentry-mode --gpg-option loopback --gpg-option --passphrase --gpg-option $PGP_PASSWORD"
publish-maven-auth-options := "--user env:OSSRH_USERNAME --password env:OSSRH_PASSWORD --gpg-key $PGP_KEY_ID --gpg-option --pinentry-mode --gpg-option loopback"

setup-ide:
	@scala-cli --power setup-ide .

show-version:
	@echo {{project-version}}

publish-maven:
	scala-cli --power publish ./*.scala --project-version {{project-version}} {{publish-maven-auth-options}}

publish-local:
	@scala-cli --power publish local ./*.scala --project-version {{project-version}} --suppress-experimental-feature-warning

publish-local-snapshot:
	@scala-cli --power publish local ./*.scala --project-version 0.3.0-SNAPSHOT --suppress-experimental-feature-warning

test-docs:
	cd docs && just test-snippets

test:
	#!/usr/bin/env bash
	set -euo pipefail
	tests_dir="{{justfile_directory()}}/tests"
	# normal run (./\*.scala, not `.`: scripts/ must stay out of the project build - the runner script itself
	# depends on the published SNAPSHOT, which would be a chicken-and-egg on a clean machine)
	output=$(scala-cli --power run ./*.scala --main-class com.kubuszok.scalaclimdspec.testSnippets -- "$tests_dir" 2>&1) || { echo "$output"; exit 1; }
	echo "$output"
	echo "$output" | grep -q "All snippets run succesfully!" || { echo "FAIL: expected all snippets to succeed"; exit 1; }
	echo "$output" | grep -q "6 succeed, 2 ignored" || { echo "FAIL: basic suite counts mismatch"; exit 1; }
	echo "$output" | grep -q "2 succeed, 0 ignored" || { echo "FAIL: cross-compilation suite counts mismatch"; exit 1; }
	echo "$output" | grep -q "3 succeed, 0 ignored" || { echo "FAIL: multi-file suite counts mismatch"; exit 1; }
	# compile-only run
	output=$(scala-cli --power run ./*.scala --main-class com.kubuszok.scalaclimdspec.testSnippets -- --compile-only "$tests_dir" 2>&1) || { echo "$output"; exit 1; }
	echo "$output"
	echo "$output" | grep -q "All snippets run succesfully!" || { echo "FAIL: expected all snippets to succeed in compile-only mode"; exit 1; }
	echo "All tests passed!"
