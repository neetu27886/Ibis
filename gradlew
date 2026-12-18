
APP_NAME="Gradle"

APP_BASE_NAME=`basename "$0"`

DIR="$( cd "$( dirname "$( readlink -f "$0" )" )"/..

CLASSPATH=$DIR/gradle/wrapper/gradle-wrapper.jar

if [ -z "$JAVA_HOME" ] ; then

    JAVA_EXE="java"

else

    JAVA_EXE="$JAVA_HOME/bin/java"

fi

exec "$JAVA_EXE" $DEFAULT_JVM_OPTS $APP_OPTS -classpath "$CLASSPATH" org.gradle.wrapper.GradleWrapperMain "$@"
