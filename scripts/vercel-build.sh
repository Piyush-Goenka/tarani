#!/bin/sh
# Builds the landing page and the family dashboard into one static folder for Vercel.
# The dashboard is served under /dashboard/, with the demo data at /dashboard/?key=demo.
set -e
SITE_URL=https://tarani.io VITE_DASHBOARD_DEMO_URL='/dashboard/?key=demo' npm run build --prefix website
npm run build --prefix dashboard
mkdir -p vercel-out/dashboard
cp -R website/dist/. vercel-out/
cp -R dashboard/dist/. vercel-out/dashboard/
