from app.services.firestore_service import create_document, get_document
from app.core.security import hash_password

email = input("Enter administrator email: ").strip().lower()
full_name = input("Enter administrator name: ").strip()
password = input("Enter administrator password: ")

if get_document("users", email):
    print("An account with this email already exists.")
else:
    admin_data = {
        "full_name": full_name,
        "email": email,
        "password_hash": hash_password(password),
        "role": "administrator",
        "phone": None,
        "is_active": True
    }

    create_document(
        collection_name="users",
        data=admin_data,
        document_id=email
    )
    print("Administrator account created successfully!")

    