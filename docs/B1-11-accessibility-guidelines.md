# Accessibility and Elderly-Friendly Wireframe Guidelines (B1-11)

**Project:** Hamyar (همیار) — Intelligent Persian Health Assistant  
**Task ID:** B1-11  
**Sprint:** Sprint 1  
**Target Audience:** Patients, Elderly Users, Family Contacts, Doctors  
**Design Standard:** WCAG 2.1 Level AA + Elderly-Friendly UX Heuristics  

---

## 1. Overview and Core Philosophy

Hamyar is designed as a Persian RTL healthcare assistant with a primary focus on accessibility for elderly individuals (age 60+) and patients managing chronic conditions. Because elderly users frequently experience declining visual acuity, reduced motor dexterity, and cognitive fatigue when interacting with dense digital interfaces, all low-fidelity wireframes strictly adhere to the rules outlined in this document.

---

## 2. Typography Hierarchy and Scaling

| Level | Role in UI | Font Size (rem / px) | Font Weight | Line Height |
|---|---|---|---|---|
| **Title / Hero** | Page title & main brand | 1.875rem (30px) | 800 (Extra Bold) | 1.3 |
| **Heading 1** | Section titles | 1.5rem (24px) | 700 (Bold) | 1.4 |
| **Heading 2** | Card & module titles | 1.25rem (20px) | 700 (Bold) | 1.4 |
| **Body (Elderly Base)** | Standard reading text | 1.0625rem (17px) | 400–500 (Regular) | 1.6 |
| **Subtext / Table** | Secondary information | 0.9375rem (15px) | 500 (Medium) | 1.5 |
| **Caption / Hint** | Field hints, metadata | 0.8125rem (13px) | 400 (Regular) | 1.4 |

### Rules:
1. **Readable Base Size:** Standard web base font (14–16px) is insufficient for elderly users. The base font size across Hamyar is set to at least **17px**.
2. **High Line Spacing:** Line height is fixed at **1.6** for body text to avoid visual overcrowding.
3. **Persian Font Selection:** Standard legible Persian typefaces (`Vazirmatn`, `Sahel`, `Tahoma`, system-ui) are utilized with native RTL orientation (`dir="rtl"`).

---

## 3. Touch Target and Button Sizing

| Button Variant | Min Height | Min Width | Padding | Usage Scenario |
|---|---|---|---|---|
| **Primary Large (`.wf-btn-lg`)** | 56px | 100% or 200px | 12px 28px | Critical actions: "ثبت یادآور جدید", "ورود", "تأیید نوبت" |
| **Standard (`.wf-btn`)** | 48px | 120px | 10px 20px | Regular actions: "انصراف", "ویرایش", "مشاهده تقویم" |
| **Mobile Navigation Item** | 48px | 60px | 8px 10px | Bottom navigation bar tabs |
| **List Row Tap Area** | 64px | 100% | 16px | Clickable reminder and appointment rows |

### Rules:
- **Zero Sub-48px Targets:** No interactive button, input, or link has a clickable area less than **48px × 48px**.
- **Generous Spacing:** Adjacent buttons have a minimum margin of **8px to 12px** to prevent accidental clicks caused by hand tremors.

---

## 4. Input Field Design and Clear Form Labels

1. **Persistent Labels:** Labels are permanently positioned **above** the input field (`display: block; margin-bottom: 6px;`). They never disappear or convert into floating placeholders when the user starts typing.
2. **Input Dimensions:** Minimum input height is **48px** with a **2px solid border**.
3. **Descriptive Hints:** Fields provide secondary hint text placed directly below the label (e.g. `(ساعت زنگ هشدار یا ارسال پیامک)`).
4. **Mandatory Field Marking:** Required inputs use both a visible symbol (`*`) and accessible metadata (`required`, `aria-required="true"`).

---

## 5. Contrast and Color Independence

### Grayscale Palette Specifications
Because these wireframes are low-fidelity and strictly grayscale:
- Background: `#ffffff` and `#f7f7f8`
- Subtle Surfaces: `#f0f0f2` and `#e4e4e7`
- Borders: `#d8d8dc` (light), `#9e9ea7` (medium), `#2c2c34` (dark)
- Text Main: `#18181b` (Contrast ratio against `#ffffff` is **17.8:1**, far exceeding WCAG AAA 7:1)
- Text Muted: `#52525b` (Contrast ratio against `#ffffff` is **7.4:1**, compliant with WCAG AAA)

### No Color Alone Rule
Status or feedback is **never communicated by color alone**:
- **Completed:** Marked with label `[✓ مصرف شده]` + solid dark border.
- **Pending:** Marked with label `[⏳ در انتظار]` + dashed border.
- **Cancelled / Skipped:** Marked with label `[✕ لغو شده]` + gray background.

---

## 6. Feedback, Error, and Confirmation Placement

1. **Inline Validation:** Error messages appear directly below the erroneous field in bold text prefixed with `[خطا]:`, linked via `aria-describedby` and `role="alert"`.
2. **Explicit User Confirmation:**
   - Any AI-generated reminder or booking proposal must be explicitly confirmed by the user via a dedicated confirmation screen (`ReminderDraftConfirmationWireframe`).
   - Confirmation screens present extracted data clearly and provide prominent "تأیید" and "ویرایش" choices.
3. **Medical Disclaimer Placement:**
   - Every symptom assessment result and appointment view includes the required disclaimer:
     > «این ارزیابی صرفاً جهت اطلاعرسانی اولیه است و تشخیص پزشکی محسوب نمیشود. برای بررسی دقیقتر با پزشک مشورت کنید.»

---

## 7. Keyboard Navigation and Focus Indication

1. **High-Visibility Focus Indicator:**
   - CSS rule: `:focus-visible { outline: 3px solid #18181b; outline-offset: 2px; }`
2. **Logical Tab Order:** Tab sequence strictly follows the natural reading order (Top-Right to Bottom-Left in Persian RTL).
3. **Skip to Content:** Main layout provides landmark navigation with `<main id="main-content">`.

---

## 8. Responsive Layout Principles

### Desktop:
- 240px persistent right sidebar with spacious navigation links.
- Multi-column grids (2 or 3 columns) for cards and stats.
- Maximum content width capped at 1200px to prevent excessive line lengths.

### Mobile:
- Single-column linear layout.
- Fixed bottom navigation bar with thumb-accessible 48px+ targets.
- Horizontal scroll eliminated (`overflow-x: hidden`).
- Action buttons stack vertically with full width (`.wf-btn-block`).

---

## 9. Verification Checklist

- [x] All text meets WCAG AA contrast ratio (> 4.5:1).
- [x] Minimum button height is 48px (56px for primary actions).
- [x] Labels are persistent and visible above all input fields.
- [x] Statuses are identified by text and icons, not color alone.
- [x] Keyboard focus ring is prominent (3px outline).
- [x] RTL layout behaves properly without horizontal overflow.
- [x] Medical disclaimer is displayed on assessment and scheduling flows.
