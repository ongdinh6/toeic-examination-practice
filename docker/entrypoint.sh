#!/bin/sh
# Starts the app. Render gives the database as DATABASE_URL (postgresql://user:password@host[:port]/db);
# Spring needs a JDBC URL without credentials (those come from DB_USERNAME / DB_PASSWORD).
set -e

if [ -z "$DB_URL" ] && [ -n "$DATABASE_URL" ]; then
  DB_URL="jdbc:postgresql://${DATABASE_URL#*@}"
  export DB_URL
fi

exec java -jar /app/app.jar
