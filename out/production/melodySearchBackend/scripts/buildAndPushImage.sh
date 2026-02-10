# ./scripts/buildAndPushImage.sh
#!/bin/bash
set -e

IMAGE_NAME="jacobstevenson/melody-search-backend"
TAG="latest"

echo "🔨 Building Docker image..."
docker build --no-cache -t $IMAGE_NAME:$TAG "/home/jisteven/jacob/job/specialCollections/melodySearchBackend/"

echo "📤 Pushing image to DockerHub..."
docker push $IMAGE_NAME:$TAG
