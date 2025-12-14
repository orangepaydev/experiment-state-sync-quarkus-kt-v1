#!/bin/bash

# --- Check for Input Argument ---
if [ -z "$1" ]; then
    echo "Usage: $0 <PORT>"
    echo "Example: $0 18081"
    exit 1
fi

# --- Configuration ---
# Capture the first command-line argument as the PORT
PORT=$1

# Define the rest of the variables
HOST="localhost"
ENDPOINT="/ndc/earmark"
URL="http://$HOST:$PORT$ENDPOINT"
NUM_REQUESTS=100
ACCOUNT_NUMBER="9876543210"
AMOUNT_IN_CENTS=1

# Define the JSON payload
PAYLOAD='{
    "accountNumber": "'"$ACCOUNT_NUMBER"'",
    "amountInCents": '"$AMOUNT_IN_CENTS"'
}'

# --- Script Execution ---
echo "Starting $NUM_REQUESTS POST requests."
echo "Target URL: $URL"
echo "Payload: $PAYLOAD"

# Start the loop from 1 up to the defined number of requests
for i in $(seq 1 $NUM_REQUESTS); do

    echo "--- Request $i of $NUM_REQUESTS ---"

    # Execute the curl command, logging output to a file
    # Note: We now use the dynamic $URL variable
    curl -sS -v -X POST \
      -H "Content-Type: application/json" \
      -d "$PAYLOAD" \
      "$URL" 2>&1 | tee "request_$i.log"

    # Optional: Add a small sleep if needed
    # sleep 0.1

done

echo "--- All $NUM_REQUESTS requests completed. ---"
echo "Check the created log files (request_1.log, request_2.log, etc.) for details."