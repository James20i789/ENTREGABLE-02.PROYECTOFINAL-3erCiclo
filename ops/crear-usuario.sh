#!/bin/sh
set -eu
exec java -cp '/usr/local/tomcat/webapps/ROOT/WEB-INF/classes:/usr/local/tomcat/webapps/ROOT/WEB-INF/lib/*' Util.CrearUsuario "$@"
