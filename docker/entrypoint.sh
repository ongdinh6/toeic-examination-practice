#!/bin/sh
# Starts the app. Render gives its internal PostgreSQL database as DATABASE_URL
# (postgresql://user:password@host[:port]/db); the app itself turns it into the JDBC URL and credentials
# (config/DatabaseUrlEnvironmentPostProcessor), so nothing needs converting here.
set -e

# Say which settings are present (never their values) to make deploy logs easy to read.
echo "entrypoint: DATABASE_URL=${DATABASE_URL:+set} DB_URL=${DB_URL:+set}"
[ -z "$DATABASE_URL$DB_URL" ] && echo "entrypoint: WARNING no database configured (set DATABASE_URL)" >&2

exec java -jar /app/app.jar
