#!/bin/bash

export PRODUCTION_DIR=$HOME/jacob/job/specialCollections/melodySearchBackend-prod

# Clear it all out
rm -rf $PRODUCTION_DIR
mkdir $PRODUCTION_DIR

# Copy everything over initially
cp -r $HOME/jacob/job/specialCollections/melodySearchBackend/* $PRODUCTION_DIR

# Delete all unnecessary files
rm -rf $PRODUCTION_DIR/.git*
rm -rf $PRODUCTION_DIR/.idea
rm -rf $PRODUCTION_DIR/tests
rm -rf $PRODUCTION_DIR/src/scripts
rm -rf $PRODUCTION_DIR/meiSearchBackend.iml
rm -rf $PRODUCTION_DIR/meiSearchBackend-prod.iml
rm -rf $PRODUCTION_DIR/melodySearchBackend.iml
rm -rf $PRODUCTION_DIR/melodySearchBackend-prod.iml
rm -rf $PRODUCTION_DIR/src/Test.java
rm -rf $PRODUCTION_DIR/src/Scratch.java
rm -rf $PRODUCTION_DIR/metadataInfo/
rm -rf $PRODUCTION_DIR/src/txtFiles/TODO.txt
rm -rf $PRODUCTION_DIR/src/txtFiles/settingUpEc2.txt
rm -rf $PRODUCTION_DIR/src/txtFiles/brainstorm.txt

# Sanitize files
sanitize_file() {
local input="$1"
shift
local tmpfile
tmpfile=$(mktemp)
sed "$@" "$input" > "$tmpfile" && mv "$tmpfile" "$input"
}

# Define paths
INPUT1=$PRODUCTION_DIR/Dockerfile

# Sanitize Dockerfile
sanitize_file "$INPUT1" \
-e 's|5000|PORT|g'

echo "✅ All files sanitized safely."

cd $PRODUCTION_DIR || exit 1

# Configurable values
REPO_NAME=${1:-"melodySearchBackend-prod"}
VISIBILITY=${2:-"public"} # or "private"

# Check if GitHub CLI is authenticated
if ! gh auth status &>/dev/null; then
echo "❌ GitHub CLI not authenticated. Run 'gh auth login' first."
exit 1
fi

# If it's not a git repo yet, initialize it
if [ ! -d .git ]; then
echo "📁 Initializing git..."
git init
git add .
git commit -m "Release"
git branch -M main
else
echo "⚠️ Git repo already exists. Delete it for a fresh start or skip initialization."
fi

# Create GitHub repo
echo "🚀 Creating GitHub repo '$REPO_NAME' ($VISIBILITY)..."
gh repo create "$REPO_NAME" --"$VISIBILITY" --source=. --remote=origin --push

# Push to GitHub (just in case push didn't happen)
echo "📤 Pushing code to GitHub..."
git push -u origin main

echo "✅ Done! Repo: https://github.com/$(gh api user --jq .login)/$REPO_NAME"