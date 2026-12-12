
print("Firebase test started!")

from app.core.firebase import db

print("Firebase module imported successfully!")

try:
    collections = list(db.collections())

    print("Firebase connection successful!")
    print("Firestore is accessible.")
    print("Existing collections:", len(collections))

except Exception as e:
    print("Firebase connection failed!")
    print("Error:", str(e))
