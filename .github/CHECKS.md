# The checks on GitHub

Every pull request, and every change to `main`, is checked by `.github/workflows/checks.yml`. Each part of the app has
a job of its own (Mail list, Calendar, Settings, …), so the list under a pull request names the part that broke. One
failing does not stop the others.

## Finding what failed

- **In the pull request:** the failed job by name, such as "Calendar and contacts". Under "Files changed", the error
  is also marked at the line of the test that failed.
- **In the job:** its summary gives each failed test, what was expected and what came, and the command that runs the same
  check on your own machine.
- **In "All checks":** one table of every check, the failed ones first.

A check also fails when one of its tests did not run, for want of the server's code: a tick means it was tried.

## With the server

The app and the server are two repositories, and two checks here compare them, with the server as it is now:

- **Works with the server**: every message the server can send is translated here, and nothing is kept that is no longer said.
- **Asks the server only for what it has**: every address the app asks for is there, and its answers can be read.

## On your own machine

    node scripts/checks.mjs list                    # every check, and how many test files it has
    node scripts/checks.mjs run android calendar    # one of them

They need Java 17, the Android SDK and Node.js. "Works with the server" also needs the `dakiya` repository beside this
one, or where `DAKIYA_SERVER` says.

## Adding to them

- **A new test file** needs nothing: it runs in the check whose entry its name starts with, or in "General".
- **A new check** is one line in `.github/checks.json`: an id, the name to show, and how its test classes' names start.
- **A renamed or removed test file** that an entry named fails "List the checks", which says which entry to put right.

- **A test on another version of Android** (`@Config(sdk = …)`) needs that version in `TestAndroidsTest.kt` too: the
  versions named there are downloaded once and kept from one run to the next.

## Before merging

In the repository's settings, under branch protection for `main`, require the one check **All checks**.
