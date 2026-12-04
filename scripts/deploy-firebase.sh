#!/usr/bin/env bash
# KapiKluska Firebase Production Deployment Script
echo "Starting production deployment of Firestore and Storage rules for project: kapi-kluska"
firebase deploy --only firestore,storage --project kapi-kluska
echo "Deployment process completed."
