#!/usr/bin/env bash
# Builds the poll service from source with Cloud Build (using the Dockerfile) and deploys it
# to Cloud Run, connected to the Cloud SQL database made by deploy/setup-cloud.sh (issue #38).
# Run from the repository root to deploy or redeploy the current checkout:
#
#   deploy/deploy.sh
#
# The database password comes from Secret Manager at run time; nothing secret is passed on
# the command line or stored in the repository.
#
# AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei.
set -euo pipefail

PROJECT="${PROJECT:-lecoders-poll-service}"
REGION="${REGION:-us-east1}"
SERVICE="${SERVICE:-poll-service}"
INSTANCE="${INSTANCE:-poll-db}"
DATABASE="${DATABASE:-pollservice}"
DB_USER="${DB_USER:-pollservice}"
SECRET="${SECRET:-poll-db-password}"

CONNECTION="$PROJECT:$REGION:$INSTANCE"
# Google's Cloud SQL socket factory connects through the instance name, so the database needs
# no public IP allow-list.
DB_URL="jdbc:postgresql:///$DATABASE?cloudSqlInstance=$CONNECTION&socketFactory=com.google.cloud.sql.postgres.SocketFactory"

# The smallest Cloud SQL tier allows about 25 connections, so Cloud Run is capped at 3
# instances with 5 pooled connections each.
gcloud run deploy "$SERVICE" --quiet \
    --project="$PROJECT" --region="$REGION" \
    --source=. \
    --allow-unauthenticated \
    --add-cloudsql-instances="$CONNECTION" \
    --set-env-vars="DB_URL=$DB_URL,DB_USER=$DB_USER,SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=5" \
    --set-secrets="DB_PASSWORD=$SECRET:latest" \
    --memory=1Gi --cpu=1 --cpu-boost \
    --min-instances=0 --max-instances=3

URL="$(gcloud run services describe "$SERVICE" --project="$PROJECT" --region="$REGION" \
    --format='value(status.url)')"
echo "Deployed: $URL"
