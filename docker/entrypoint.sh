#!/bin/sh
# Starts the app. Render gives the database as DATABASE_URL (postgresql://user:password@host[:port]/db).
# Spring needs a JDBC URL without credentials, plus the user name and password separately.
# DB_USERNAME / DB_PASSWORD win when set (render.yaml sets them); otherwise they are taken from DATABASE_URL,
# so a service created by hand with only DATABASE_URL still works.
set -e

if [ -n "$DATABASE_URL" ]; then
  rest=${DATABASE_URL#*://}          # user:password@host:port/db
  case "$rest" in
    *@*)
      userinfo=${rest%%@*}           # user:password
      [ -z "$DB_USERNAME" ] && DB_USERNAME=${userinfo%%:*}
      case "$userinfo" in
        *:*) [ -z "$DB_PASSWORD" ] && DB_PASSWORD=${userinfo#*:} ;;
      esac
      rest=${rest#*@}
      ;;
  esac
  [ -z "$DB_URL" ] && DB_URL="jdbc:postgresql://$rest"
  export DB_URL DB_USERNAME DB_PASSWORD
fi

# Say which settings are present (never their values) to make deploy logs easy to read.
echo "entrypoint: DB_URL=${DB_URL:+set} DB_USERNAME=${DB_USERNAME:+set} DB_PASSWORD=${DB_PASSWORD:+set}"
[ -z "$DB_PASSWORD" ] && echo "entrypoint: WARNING no database password (set DATABASE_URL or DB_PASSWORD)" >&2

exec java -jar /app/app.jar
