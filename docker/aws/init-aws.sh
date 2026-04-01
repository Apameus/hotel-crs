#!/bin/bash
TABLE_NAME="hotel-crs"
MAIN_QUEUE_NAME="hotel-crs-domain-events.fifo"
RESERVATION_CREATED_EVENTS_QUEUE_NAME="reservation-created"

echo "Initializing LocalStack AWS resources..."

awslocal sqs create-queue \
  --queue-name $MAIN_QUEUE_NAME \
  --attributes '{
    "FifoQueue":"true",
    "ContentBasedDeduplication":"false",
    "DeduplicationScope":"messageGroup",
    "FifoThroughputLimit":"perMessageGroupId",
    "ReceiveMessageWaitTimeSeconds":"20",
    "VisibilityTimeout":"50"
  }'

awslocal sqs create-queue \
  --queue-name "$RESERVATION_CREATED_EVENTS_QUEUE_NAME"

awslocal dynamodb create-table \
  --table-name $TABLE_NAME \
  --attribute-definitions \
      AttributeName=PK,AttributeType=S \
      AttributeName=SK,AttributeType=S \
      AttributeName=GSI1PK,AttributeType=S \
      AttributeName=GSI1SK,AttributeType=S \
  --key-schema \
      AttributeName=PK,KeyType=HASH \
      AttributeName=SK,KeyType=RANGE \
  --billing-mode PAY_PER_REQUEST \
  --global-secondary-indexes \
      '[
        {
          "IndexName":"GSI1",
          "KeySchema":[
            {"AttributeName":"GSI1PK","KeyType":"HASH"},
            {"AttributeName":"GSI1SK","KeyType":"RANGE"}
          ],
          "Projection":{"ProjectionType":"ALL"}
        }
      ]'

echo "LocalStack resources initialized."