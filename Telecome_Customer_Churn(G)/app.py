import os

import joblib
import pandas as pd
import streamlit as st

st.set_page_config(
    page_title="Customer Churn Prediction",
    page_icon="📊",
    layout="wide",
)

st.markdown(
    """
    <style>
    .main-card {
        background-color: #ffffff;
        border-radius: 12px;
        padding: 24px;
        box-shadow: 0 4px 12px rgba(0, 0, 0, 0.06);
        margin-bottom: 20px;
        border: 1px solid #e8e8e8;
    }
    .metric-card {
        background: linear-gradient(135deg, #f5f7fa 0%, #c3cfe2 100%);
        border-radius: 12px;
        padding: 20px;
        text-align: center;
        box-shadow: 0 2px 8px rgba(0,0,0,0.04);
    }
    .metric-value {
        font-size: 28px;
        font-weight: 700;
        color: #2c3e50;
    }
    .metric-label {
        font-size: 14px;
        color: #7f8c8d;
        margin-top: 4px;
    }
    .result-card-stay {
        background: linear-gradient(135deg, #d4edda 0%, #c3e6cb 100%);
        border-radius: 16px;
        padding: 32px;
        text-align: center;
        box-shadow: 0 8px 24px rgba(0,0,0,0.08);
        border: 1px solid #b1dfbb;
    }
    .result-card-leave {
        background: linear-gradient(135deg, #f8d7da 0%, #f5c6cb 100%);
        border-radius: 16px;
        padding: 32px;
        text-align: center;
        box-shadow: 0 8px 24px rgba(0,0,0,0.08);
        border: 1px solid #f1b0b7;
    }
    </style>
    """,
    unsafe_allow_html=True,
)

CONTRACT_TYPES = ["Month-to-month", "One year", "Two year"]
CONTRACT_MAP = {c: i for i, c in enumerate(sorted(CONTRACT_TYPES))}

MODEL_PATH = "model.pkl"
model = None
if os.path.exists(MODEL_PATH):
    model = joblib.load(MODEL_PATH)

# ── Header ────────────────────────────────────────────────────────────────
header_col1, header_col2 = st.columns([0.85, 0.15])
with header_col1:
    st.title("📊 Customer Churn Prediction")
    st.caption("Predict customer churn risk using machine learning insights.")
with header_col2:
    st.image(
        "https://cdn-icons-png.flaticon.com/512/2922/2922506.png",
        width=80,
    )

st.divider()

# ── Metrics bar ───────────────────────────────────────────────────────────
metrics_container = st.container()
with metrics_container:
    if os.path.exists("data.csv"):
        df = pd.read_csv("data.csv")
        m1, m2, m3, m4 = st.columns(4)
        with m1:
            st.markdown(
                f"""
                <div class="metric-card">
                    <div class="metric-value">{len(df):,}</div>
                    <div class="metric-label">👥 Total Customers</div>
                </div>
                """,
                unsafe_allow_html=True,
            )
        with m2:
            churn_rate = df["churn"].mean() * 100
            st.markdown(
                f"""
                <div class="metric-card">
                    <div class="metric-value">{churn_rate:.1f}%</div>
                    <div class="metric-label">📉 Churn Rate</div>
                </div>
                """,
                unsafe_allow_html=True,
            )
        with m3:
            avg_tenure = df["tenure_months"].mean()
            st.markdown(
                f"""
                <div class="metric-card">
                    <div class="metric-value">{avg_tenure:.0f}</div>
                    <div class="metric-label">📅 Avg Tenure (mo)</div>
                </div>
                """,
                unsafe_allow_html=True,
            )
        with m4:
            avg_revenue = df["monthly_charges"].mean()
            st.markdown(
                f"""
                <div class="metric-card">
                    <div class="metric-value">${avg_revenue:.2f}</div>
                    <div class="metric-label">💰 Avg Monthly Charge</div>
                </div>
                """,
                unsafe_allow_html=True,
            )
    else:
        st.info("ℹ️ Train the model and generate `data.csv` to see dataset metrics.")

st.divider()

# ── Main layout ───────────────────────────────────────────────────────────
left_col, right_col = st.columns([0.45, 0.55])

with left_col:
    st.markdown("### 📝 Customer Information")
    input_card = st.container()
    with input_card:
        with st.form("prediction_form"):
            c1, c2 = st.columns(2)
            with c1:
                age = st.number_input("👤 Age", min_value=18, max_value=100, value=30)
                monthly_charges = st.number_input("💵 Monthly Charges", min_value=0.0, value=50.0)
                contract_type = st.selectbox("📄 Contract Type", CONTRACT_TYPES)
                payment_delay = st.number_input("⏰ Payment Delay (days)", min_value=0, max_value=365, value=0)
            with c2:
                tenure = st.number_input("📅 Tenure (months)", min_value=0, max_value=120, value=12)
                support_calls = st.number_input("📞 Support Calls", min_value=0, max_value=50, value=0)
                internet_usage = st.number_input("🌐 Internet Usage (GB)", min_value=0.0, value=100.0)

            submitted = st.form_submit_button("🔮 Predict Churn", use_container_width=True)

with right_col:
    st.markdown("### 🔎 Prediction Result")
    result_container = st.container()
    with result_container:
        if submitted:
            if model is None:
                st.error(f"Trained model not found at `{MODEL_PATH}`. Please run `model.py` first.")
            else:
                features = [
                    [float(age),
                     float(tenure),
                     float(monthly_charges),
                     float(support_calls),
                     CONTRACT_MAP[contract_type],
                     float(internet_usage),
                     float(payment_delay)],
                ]
                proba = model.predict_proba(features)[0]
                stay_proba = proba[0] * 100
                leave_proba = proba[1] * 100

                if stay_proba >= leave_proba:
                    st.markdown(
                        f"""
                        <div class="result-card-stay">
                            <div style="font-size: 48px; margin-bottom: 8px;">✅</div>
                            <h2 style="margin: 0; color: #155724;">Likely to Stay</h2>
                            <p style="font-size: 20px; margin: 12px 0 0 0; color: #155724;">
                                Confidence: <strong>{stay_proba:.2f}%</strong>
                            </p>
                        </div>
                        """,
                        unsafe_allow_html=True,
                    )
                else:
                    st.markdown(
                        f"""
                        <div class="result-card-leave">
                            <div style="font-size: 48px; margin-bottom: 8px;">⚠️</div>
                            <h2 style="margin: 0; color: #721c24;">Likely to Leave</h2>
                            <p style="font-size: 20px; margin: 12px 0 0 0; color: #721c24;">
                                Confidence: <strong>{leave_proba:.2f}%</strong>
                            </p>
                        </div>
                        """,
                        unsafe_allow_html=True,
                    )

                st.markdown("#### 📊 Probability Breakdown")
                pb1, pb2 = st.columns(2)
                with pb1:
                    st.metric(label="Stay", value=f"{stay_proba:.2f}%")
                with pb2:
                    st.metric(label="Leave", value=f"{leave_proba:.2f}%")
        else:
            st.markdown(
                """
                <div class="main-card" style="text-align: center; padding: 40px;">
                    <div style="font-size: 48px; opacity: 0.3;">🔮</div>
                    <p style="color: #888; margin-top: 12px;">
                        Fill in the customer details and click <strong>Predict Churn</strong>
                        to see the result.
                    </p>
                </div>
                """,
                unsafe_allow_html=True,
            )
