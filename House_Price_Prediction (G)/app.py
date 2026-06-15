import streamlit as st
import joblib
import pandas as pd

st.set_page_config(
    page_title="House Price Prediction",
    page_icon="🏠",
    layout="wide"
)

st.markdown("""
<style>
    .block-container {
        padding-top: 2rem;
        padding-bottom: 2rem;
    }
    [data-testid="stMetricValue"] {
        font-size: 1.6rem !important;
        font-weight: 700 !important;
    }
</style>
""", unsafe_allow_html=True)

st.title("🏠 House Price Prediction")
st.caption("Estimate property market values with machine learning")
st.divider()

with st.container(border=True):
    st.subheader("📊 Market at a Glance")
    c1, c2, c3 = st.columns(3)
    with c1:
        st.markdown("📈 **Market Overview**")
        st.markdown(
            "Analyze current housing demand, supply trends, "
            "and regional price dynamics."
        )
    with c2:
        st.markdown("💹 **Price Trends**")
        st.markdown(
            "Review historical price movements and identify "
            "patterns in property valuations."
        )
    with c3:
        st.markdown("💡 **Key Insights**")
        st.markdown(
            "Understand the critical factors that drive "
            "property prices in the market."
        )

st.markdown(" ")

with st.container(border=True):
    st.subheader("🔍 Prediction")
    left, right = st.columns([1, 1], gap="large")

    with left:
        st.markdown("#### 🏡 Property Specifications")
        st.markdown("Enter the property details below.")
        st.divider()
        area = st.number_input("Area (sq ft)", min_value=0.0, step=100.0)
        bedrooms = st.number_input("Bedrooms", min_value=0, step=1)
        bathrooms = st.number_input("Bathrooms", min_value=0.0, step=0.5)
        house_age = st.number_input("House Age", min_value=0, step=1)
        parking_spaces = st.number_input("Parking Spaces", min_value=0, step=1)
        st.divider()
        predict_clicked = st.button(
            "🔮 Predict Price",
            type="primary",
            use_container_width=True
        )

    with right:
        st.markdown("#### 💰 Prediction Result")
        st.markdown("Your estimated market value will appear here.")
        st.divider()

        if predict_clicked:
            model = joblib.load("house_price_model.pkl")
            features = pd.DataFrame([{
                "area": area,
                "bedrooms": bedrooms,
                "bathrooms": bathrooms,
                "house_age": house_age,
                "parking": parking_spaces
            }])
            prediction = model.predict(features)[0]

            st.success("🎉 Prediction Complete!")
            st.metric(label="Predicted Price", value=f"${prediction:,.2f}")

            summary = (
                f"**House Summary:**  \n"
                f"- **Area:** {area:,.0f} sq ft  \n"
                f"- **Bedrooms:** {bedrooms}  \n"
                f"- **Bathrooms:** {bathrooms}  \n"
                f"- **House Age:** {house_age} years  \n"
                f"- **Parking Spaces:** {parking_spaces}"
            )
            st.info(summary)
        else:
            st.markdown("---")
            st.markdown(
                "<div style='text-align:center; color:#888; padding-top:2rem;'>"
                "<div style='font-size:2.5rem; margin-bottom:0.5rem;'>🏠</div>"
                "<p>No prediction yet.<br>Fill in the details and click Predict.</p>"
                "</div>",
                unsafe_allow_html=True
            )

st.markdown(" ")

with st.container(border=True):
    st.subheader("📋 Data Preview")
    st.markdown(
        "Explore a sample of the training dataset used to build the prediction model."
    )
    st.divider()
    try:
        df = pd.read_csv("house_data.csv")
        st.dataframe(df.head(100), height=400, use_container_width=True)
        st.divider()
        s1, s2, s3, s4 = st.columns(4)
        s1.metric("Total Records", f"{len(df):,}")
        s2.metric("Avg Price", f"${df['price'].mean():,.0f}")
        s3.metric("Avg Area", f"{df['area'].mean():,.0f} sq ft")
        s4.metric("Avg Age", f"{df['house_age'].mean():.0f} yrs")
    except Exception as e:
        st.error(f"Could not load dataset: {e}")

st.markdown(" ")

with st.container(border=True):
    st.subheader("ℹ️ About")
    st.markdown("""
    **House Price Prediction** is a machine-learning web application built with **Streamlit**.

    The model behind this app is a **Linear Regression** model trained on a synthetic dataset
    of **5,000 property records**. It estimates house prices based on five key features:
    living area, number of bedrooms and bathrooms, property age, and available parking spaces.

    | Detail | Value |
    |--------|-------|
    | Framework | Streamlit |
    | Model | Scikit-learn Linear Regression |
    | Dataset | 5,000 synthetic records |
    | MAE | ~$19,600 |
    | RMSE | ~$24,600 |
    | R² Score | ~0.96 |
    """)

st.markdown(" ")
st.markdown(
    "<p style='text-align:center; color:#94a3b8;'>Built with ❤️ using Streamlit</p>",
    unsafe_allow_html=True
)
