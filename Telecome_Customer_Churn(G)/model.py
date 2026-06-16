import csv
import joblib
from sklearn.model_selection import train_test_split
from sklearn.ensemble import RandomForestClassifier
from sklearn.metrics import accuracy_score, precision_score, recall_score, f1_score


def load_data(path):
    rows = []
    with open(path, newline="") as f:
        reader = csv.DictReader(f)
        for row in reader:
            rows.append(row)
    return rows


def encode_and_split(rows):
    contract_types = sorted({r["contract_type"] for r in rows})
    contract_map = {c: i for i, c in enumerate(contract_types)}

    X = []
    y = []
    for r in rows:
        X.append([
            float(r["customer_age"]),
            float(r["tenure_months"]),
            float(r["monthly_charges"]),
            float(r["support_calls"]),
            contract_map[r["contract_type"]],
            float(r["internet_usage"]),
            float(r["payment_delay_days"]),
        ])
        y.append(int(r["churn"]))

    return train_test_split(X, y, test_size=0.2, random_state=42)


def main():
    rows = load_data("data.csv")
    X_train, X_test, y_train, y_test = encode_and_split(rows)

    clf = RandomForestClassifier(n_estimators=100, random_state=42)
    clf.fit(X_train, y_train)

    y_pred = clf.predict(X_test)

    accuracy = accuracy_score(y_test, y_pred)
    precision = precision_score(y_test, y_pred, average="binary")
    recall = recall_score(y_test, y_pred, average="binary")
    f1 = f1_score(y_test, y_pred, average="binary")

    print(f"Accuracy:  {accuracy:.4f}")
    print(f"Precision: {precision:.4f}")
    print(f"Recall:    {recall:.4f}")
    print(f"F1 Score:  {f1:.4f}")

    joblib.dump(clf, "model.pkl")


if __name__ == "__main__":
    main()
