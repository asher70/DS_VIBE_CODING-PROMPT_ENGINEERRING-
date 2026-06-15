import streamlit as st
import pandas as pd
from model import train_model

st.set_page_config(
    page_title="Student Marks Prediction",
    page_icon="📚",
    layout="centered",
)

st.markdown("""
    <style>
        .main-title { text-align: center; color: #1f77b4; font-size: 2.2rem; font-weight: 700; margin-bottom: 0.5rem; }
        .sub-title { text-align: center; color: #555; font-size: 1rem; margin-bottom: 2rem; }
        .card { background-color: #f9f9f9; border-radius: 12px; padding: 1.5rem; margin-bottom: 1.5rem; box-shadow: 0 2px 8px rgba(0,0,0,0.05); }
        .result-card { background-color: #eef6ff; border-radius: 12px; padding: 1.5rem; margin-top: 1.5rem; box-shadow: 0 2px 8px rgba(0,0,0,0.05); }
        .metric-label { color: #666; font-size: 0.9rem; margin-bottom: 0.3rem; }
        .metric-value { color: #1f77b4; font-size: 1.8rem; font-weight: 700; }
    </style>
""", unsafe_allow_html=True)

st.markdown('<div class="main-title">📚 Student Marks Prediction</div>', unsafe_allow_html=True)
st.markdown('<div class="sub-title">Enter your details below to get a predicted score</div>', unsafe_allow_html=True)

st.markdown('<div class="card">', unsafe_allow_html=True)

col1, col2 = st.columns(2)

with col1:
    st.markdown('<div class="metric-label">Hours Studied (per week)</div>', unsafe_allow_html=True)
    hours_studied = st.number_input("", min_value=0.0, max_value=168.0, value=10.0, step=0.5, label_visibility="collapsed")

    st.markdown('<div class="metric-label">Previous Marks</div>', unsafe_allow_html=True)
    previous_marks = st.number_input("", min_value=0.0, max_value=100.0, value=50.0, step=1.0, label_visibility="collapsed")

    st.markdown('<div class="metric-label">Sleep Hours (per night)</div>', unsafe_allow_html=True)
    sleep_hours = st.number_input("", min_value=0.0, max_value=24.0, value=7.0, step=0.5, label_visibility="collapsed")

with col2:
    st.markdown('<div class="metric-label">Attendance Percentage</div>', unsafe_allow_html=True)
    attendance = st.slider("", min_value=0, max_value=100, value=75, label_visibility="collapsed")

    st.markdown('<div class="metric-label">Assignments Completed</div>', unsafe_allow_html=True)
    assignments_completed = st.number_input("", min_value=0, max_value=100, value=5, step=1, label_visibility="collapsed")

st.markdown('</div>', unsafe_allow_html=True)

centered = st.columns([1, 2, 1])
with centered[1]:
    predict_clicked = st.button("🎯 Predict Marks", use_container_width=True)

if predict_clicked:
    errors = []

    if hours_studied < 0:
        errors.append("Hours Studied cannot be negative.")

    if not (0 <= attendance <= 100):
        errors.append("Attendance must be between 0 and 100.")

    if not (0 <= previous_marks <= 100):
        errors.append("Previous Marks must be between 0 and 100.")

    if not (0 <= sleep_hours <= 24):
        errors.append("Sleep Hours must be between 0 and 24.")

    if assignments_completed < 0:
        errors.append("Assignments Completed cannot be negative.")

    if errors:
        st.markdown('<div class="card">', unsafe_allow_html=True)
        for error in errors:
            st.error(error)
        st.markdown('</div>', unsafe_allow_html=True)
    else:
        model = train_model()

        input_data = pd.DataFrame([{
            "hours_studied": hours_studied,
            "attendance": attendance,
            "previous_marks": previous_marks,
            "sleep_hours": sleep_hours,
            "assignments_completed": assignments_completed,
        }])

        prediction = model.predict(input_data)[0]
        prediction = max(0.0, min(100.0, prediction))

        st.markdown('<div class="result-card">', unsafe_allow_html=True)

        res_col1, res_col2 = st.columns(2)

        with res_col1:
            st.markdown('<div class="metric-label">Predicted Final Marks</div>', unsafe_allow_html=True)
            st.markdown(f'<div class="metric-value">{prediction:.2f} / 100</div>', unsafe_allow_html=True)

        with res_col2:
            if prediction >= 75:
                st.success("🌟 Good performance!")
            elif prediction >= 50:
                st.info("📊 Average performance.")
            else:
                st.warning("📉 Needs improvement.")

        st.markdown("<br>", unsafe_allow_html=True)
        st.progress(int(prediction), text=f"Score: {prediction:.0f}%")

        st.markdown('</div>', unsafe_allow_html=True)
