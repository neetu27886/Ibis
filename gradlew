#!/usr/bin/env sh
##############################################################################
Add appropriate JVM start up JVM_OPTS, DEFAULT_JVM_OPTS, etc.
APP_NAME="Gradle"
APP_BASE_NAME=basename "$0"
Use the maximum available, or set MAX_POSSIBLE as a default.
JAVA_EXE=which java
if [ -z "$JAVA_EXE" ] ; then
echo "Cannot find 'java', your JAVA_HOME, or any java installation on your PATH." >&2
echo "Please set JAVA_HOME and try again." >&2
exit 1
fi
…
