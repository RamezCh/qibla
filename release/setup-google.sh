#!/usr/bin/env bash
# Run once in Google Cloud Shell. Lets the Release job of this repository's main branch sign in as one
# robot account, without a key file. The account can do nothing until it is invited in Play Console.
set -euo pipefail
repo_id=1510632375 owner_id=143877823 # RamezCh/qibla. Numbers can't be taken over by a renamed account.

project=$(gcloud projects list --filter='labels.use=qibla-release' --format='value(projectId)' --limit=1)
if [[ -z "$project" ]]; then
  project="qibla-release-$(od -An -N3 -tx1 /dev/urandom | tr -d ' \n')"
  gcloud projects create "$project" --name="Qibla release" --labels=use=qibla-release
fi
number=$(gcloud projects describe "$project" --format='value(projectNumber)')
account="play-release@$project.iam.gserviceaccount.com"
pool="projects/$number/locations/global/workloadIdentityPools/github"

retry() { for _ in 1 2 3 4 5 6; do "$@" && return; echo "Google isn't ready yet, trying again in 10 seconds."; sleep 10; done; return 1; }

retry gcloud services enable androidpublisher.googleapis.com iam.googleapis.com iamcredentials.googleapis.com sts.googleapis.com --project="$project"
gcloud iam service-accounts describe "$account" --project="$project" >/dev/null 2>&1 ||
  retry gcloud iam service-accounts create play-release --display-name="Qibla release" --project="$project"
gcloud iam workload-identity-pools describe github --location=global --project="$project" >/dev/null 2>&1 ||
  retry gcloud iam workload-identity-pools create github --location=global --display-name="GitHub" --project="$project"
gcloud iam workload-identity-pools providers describe qibla --workload-identity-pool=github --location=global --project="$project" >/dev/null 2>&1 ||
  retry gcloud iam workload-identity-pools providers create-oidc qibla --workload-identity-pool=github --location=global --project="$project" \
    --issuer-uri="https://token.actions.githubusercontent.com" \
    --attribute-mapping="google.subject=assertion.sub,attribute.repository_id=assertion.repository_id" \
    --attribute-condition="assertion.repository_owner_id=='$owner_id' && assertion.repository_id=='$repo_id' && assertion.ref=='refs/heads/main' && assertion.environment=='closed-test'"
retry gcloud iam service-accounts add-iam-policy-binding "$account" --project="$project" --condition=None \
  --role=roles/iam.workloadIdentityUser --member="principalSet://iam.googleapis.com/$pool/attribute.repository_id/$repo_id" >/dev/null

echo
echo "Done. These two lines are not secret:"
echo "GOOGLE_ACCOUNT=$account"
echo "GOOGLE_PROVIDER=$pool/providers/qibla"
