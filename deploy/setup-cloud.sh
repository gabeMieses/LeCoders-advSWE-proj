#!/usr/bin/env bash
# One-time setup of the Google Cloud resources the poll service needs (issue #38).
# Safe to re-run: steps that already exist are skipped. Run from the repository root after
# `gcloud auth login`, against a project that already has billing linked.
#
#   deploy/setup-cloud.sh
#
# Creates:
#   - the Cloud Run, Cloud SQL, Cloud Build, Artifact Registry and Secret Manager APIs
#   - Cloud SQL PostgreSQL 16 instance $INSTANCE (smallest tier), database and user
#   - a random database password, stored only in Secret Manager as $SECRET
#   - access for Cloud Run's service account to Cloud SQL and that one secret
# The password is never printed, written to a file or committed.
#
# AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei.
set -euo pipefail

PROJECT="${PROJECT:-lecoders-poll-service}"
REGION="${REGION:-us-east1}"
INSTANCE="${INSTANCE:-poll-db}"
DATABASE="${DATABASE:-pollservice}"
DB_USER="${DB_USER:-pollservice}"
SECRET="${SECRET:-poll-db-password}"

gcloud config set project "$PROJECT" >/dev/null

echo "Enabling APIs"
gcloud services enable run.googleapis.com sqladmin.googleapis.com cloudbuild.googleapis.com \
    artifactregistry.googleapis.com secretmanager.googleapis.com

if ! gcloud sql instances describe "$INSTANCE" >/dev/null 2>&1; then
    echo "Creating Cloud SQL instance $INSTANCE (about 10 minutes)"
    gcloud sql instances create "$INSTANCE" --database-version=POSTGRES_16 \
        --edition=ENTERPRISE --tier=db-f1-micro --region="$REGION" \
        --storage-size=10 --storage-auto-increase
fi

if ! gcloud sql databases describe "$DATABASE" --instance="$INSTANCE" >/dev/null 2>&1; then
    echo "Creating database $DATABASE"
    gcloud sql databases create "$DATABASE" --instance="$INSTANCE"
fi

if ! gcloud secrets describe "$SECRET" >/dev/null 2>&1; then
    echo "Creating user $DB_USER with a random password stored in Secret Manager as $SECRET"
    PASSWORD="$(openssl rand -base64 30 | tr -d '/+=\n')"
    printf '%s' "$PASSWORD" | gcloud secrets create "$SECRET" --data-file=- \
        --replication-policy=automatic
    if gcloud sql users list --instance="$INSTANCE" --format='value(name)' | grep -qx "$DB_USER"; then
        gcloud sql users set-password "$DB_USER" --instance="$INSTANCE" --password="$PASSWORD"
    else
        gcloud sql users create "$DB_USER" --instance="$INSTANCE" --password="$PASSWORD"
    fi
    unset PASSWORD
fi

echo "Granting Cloud Run's service account access to Cloud SQL and the password secret"
NUMBER="$(gcloud projects describe "$PROJECT" --format='value(projectNumber)')"
RUN_SA="${NUMBER}-compute@developer.gserviceaccount.com"
gcloud projects add-iam-policy-binding "$PROJECT" --member="serviceAccount:$RUN_SA" \
    --role=roles/cloudsql.client --condition=None >/dev/null
gcloud secrets add-iam-policy-binding "$SECRET" --member="serviceAccount:$RUN_SA" \
    --role=roles/secretmanager.secretAccessor >/dev/null

echo "Setup done. Deploy with deploy/deploy.sh"
