import React from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeInput,
  WireframeSection
} from '../../components/common';

/**
 * B1-11: Accessibility Wireframe Guidelines Screen
 * Displays visual reference of all accessibility rules, typography,
 * button heights, contrast, form labels, focus indicators, and elderly-friendly principles.
 */
export default function AccessibilityGuidelinesWireframe({ onNavigate }) {
  return (
    <div className="wf-accessibility-guidelines" aria-label="راهنمای دسترسی‌پذیری وایرفریم‌ها">
      <WireframePageTitle
        title="راهنمای دسترسی‌پذیری وایرفریم‌ها (B1-11)"
        subtitle="مجموعه قوانین طراحی همه‌شمول و اصول متناسب با کاربران سالمند سامانه همیار"
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate('patient-dashboard')}>داشبورد</a> » راهنمای دسترسی‌پذیری
          </span>
        }
        action={
          <WireframeButton variant="outline" onClick={() => onNavigate('patient-dashboard')}>
            بازگشت به خانه
          </WireframeButton>
        }
      />

      {/* Overview Banner */}
      <div className="wf-disclaimer-box">
        <strong>اصل محوری:</strong> تمامی وایرفریم‌های سامانه همیار سلامت بر پایه استاندارد وب دسترسی‌پذیر (WCAG 2.1 AA) و الزامات اختصاصی کاربران سالمند (Elderly-Friendly) با پالت تک‌رنگ و خاکستری طراحی شده‌اند.
      </div>

      {/* 1. Typography Hierarchy */}
      <WireframeSection
        title="۱. سلسله‌مراتب تایپوگرافی و اندازه فونت‌ها"
        description="استفاده از مقیاس متنی خوانا با اندازه پایه بزرگ‌تر از وب عمومی"
      >
        <WireframeCard>
          <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
            <div style={{ borderBottom: '1px solid var(--color-border-light)', paddingBottom: '10px' }}>
              <div style={{ fontSize: '0.8125rem', color: 'var(--color-text-muted)' }}>
                عنوان صفحه اصلی (Heading 1) — اندازه: 28px تا 30px (1.875rem) — وزن: 800
              </div>
              <div style={{ fontSize: '1.875rem', fontWeight: '800' }}>
                سامانه هوشمند سلامت همیار
              </div>
            </div>

            <div style={{ borderBottom: '1px solid var(--color-border-light)', paddingBottom: '10px' }}>
              <div style={{ fontSize: '0.8125rem', color: 'var(--color-text-muted)' }}>
                عنوان بخش‌ها و کارت‌ها (Heading 2) — اندازه: 22px تا 24px (1.5rem) — وزن: 700
              </div>
              <div style={{ fontSize: '1.5rem', fontWeight: '700' }}>
                یادآورهای امروز و زمان‌بندی مصرف داروها
              </div>
            </div>

            <div style={{ borderBottom: '1px solid var(--color-border-light)', paddingBottom: '10px' }}>
              <div style={{ fontSize: '0.8125rem', color: 'var(--color-text-muted)' }}>
                متن بدنه پیش‌فرض (Body Text) — اندازه: 17px (1.0625rem) — ارتفاع خط: 1.6
              </div>
              <div style={{ fontSize: '1.0625rem', lineHeight: '1.6' }}>
                بیماران سالمند برای خواندن نوشته‌ها در گوشی‌های هوشمند نباید نیاز به درشت‌نمایی داشته باشند؛ بنابراین اندازه پایه فونت سامانه به جای ۱۴ یا ۱۶ پیکسل، حداقل ۱۷ پیکسل در نظر گرفته شده است.
              </div>
            </div>

            <div>
              <div style={{ fontSize: '0.8125rem', color: 'var(--color-text-muted)' }}>
                زیرنویس و راهنما (Hint & Caption) — حداقل اندازه: 13px تا 14px — وزن: 500
              </div>
              <div style={{ fontSize: '0.875rem', color: 'var(--color-text-muted)' }}>
                مثال: توضیحات راهنمای فیلدها و کدهای رهگیری
              </div>
            </div>
          </div>
        </WireframeCard>
      </WireframeSection>

      {/* 2. Minimum Button Height & Touch Targets */}
      <WireframeSection
        title="۲. ابعاد دکمه‌ها و اهداف لمسی (Touch Targets)"
        description="حداقل ارتفاع لمسی ۴۸ پیکسل جهت جلوگیری از کلیک‌های اشتباه سالمندان"
      >
        <div className="wf-grid-2">
          <WireframeCard title="دکمه معمولی (حداقل ۴۸px)">
            <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginBottom: '12px' }}>
              برای تمام دکمه‌های ناوبری، تب‌ها و کنترل‌های فرعی.
            </p>
            <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
              <WireframeButton variant="primary">دکمه اصلی (48px)</WireframeButton>
              <WireframeButton variant="outline">دکمه حاشیه‌دار</WireframeButton>
            </div>
          </WireframeCard>

          <WireframeCard title="دکمه بزرگ اقدام اصلی (حداقل ۵۶px)">
            <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginBottom: '12px' }}>
              برای اقدامات مهمی مانند «ثبت یادآور»، «تأیید نوبت» و «ورود».
            </p>
            <WireframeButton variant="primary" size="lg" fullWidth>
              + ثبت یادآور جدید (56px)
            </WireframeButton>
          </WireframeCard>
        </div>
      </WireframeSection>

      {/* 3. Form Field Sizing & Clear Labels */}
      <WireframeSection
        title="۳. اندازه‌گذاری فیلدهای ورودی و برچسب‌های واضح"
        description="برچسب‌ها همیشه در بالای فیلد نمایان هستند و هرگز نباید به عنوان Placeholder پنهان شوند"
      >
        <WireframeCard>
          <div className="wf-grid-2">
            <WireframeInput
              label="عنوان دارو یا نوبت (برچسب دائمی)"
              name="sample-label"
              placeholder="متن نمونه جایگزین..."
              hint="برچسب هرگز با پر شدن فیلد محو نمی‌شود"
              required
            />

            <WireframeInput
              label="ساعت یادآوری"
              name="sample-time"
              placeholder="۰۸:۳۰"
              hint="حداقل ارتفاع کادر ورودی ۴۸ پیکسل با خط حاشیه ۲ پیکسلی"
            />
          </div>
        </WireframeCard>
      </WireframeSection>

      {/* 4. Contrast & No-Color-Alone Status Rules */}
      <WireframeSection
        title="۴. کنتراست خاکستری و عدم اتکا به رنگ تنها"
        description="وضعیت‌ها همیشه از ترکیب متن صریح + نماد + قاب مشخص استفاده می‌کنند"
      >
        <WireframeCard>
          <div className="wf-grid-3">
            <div style={{ border: '2px solid #18181b', padding: '14px', backgroundColor: '#ffffff' }}>
              <div style={{ fontWeight: 'bold' }}>[✓ مصرف شده]</div>
              <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
                به جای تکیه بر رنگ سبز، از برچسب متنی واضح، علامت تیک و قاب توپر استفاده می‌شود.
              </p>
            </div>

            <div style={{ border: '2px dashed #52525b', padding: '14px', backgroundColor: '#f4f4f5' }}>
              <div style={{ fontWeight: 'bold' }}>[⏳ در انتظار انجام]</div>
              <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
                به جای تکیه بر رنگ زرد، از نماد ساعت شنی و حاشیه خط‌چین خاکستری استفاده می‌شود.
              </p>
            </div>

            <div style={{ border: '2px solid #000000', padding: '14px', backgroundColor: '#e4e4e7' }}>
              <div style={{ fontWeight: 'bold' }}>[✕ لغو شده / مصرف نشده]</div>
              <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
                به جای تکیه بر رنگ قرمز، از نماد ضربدر و پس‌زمینه خاکستری تیره متمایز استفاده می‌شود.
              </p>
            </div>
          </div>
        </WireframeCard>
      </WireframeSection>

      {/* 5. Error & Success Message Placement */}
      <WireframeSection
        title="۵. جایگذاری پیام‌های خطا و موفقیت"
        description="پیام‌های اعتبارسنجی دقیقاً در زیر همان فیلد با تگ صریح [خطا] و اعلان صوتی/متنی نمایش می‌یابند"
      >
        <WireframeCard>
          <WireframeInput
            label="شماره تلفن همراه"
            name="error-sample"
            value="0912"
            error="شماره تلفن وارد شده ناقص است. شماره همراه باید ۱۱ رقم باشد (مثال: ۰۹۱۲۳۴۵۶۷۸۹)."
          />

          <div
            role="status"
            style={{
              border: '2px solid #18181b',
              backgroundColor: '#f4f4f5',
              padding: '12px 16px',
              marginTop: '16px'
            }}
          >
            <strong>[موفقیت]:</strong> نوبت ویزیت شما با شماره رهگیری HMY-892 با موفقیت ثبت شد.
          </div>
        </WireframeCard>
      </WireframeSection>

      {/* 6. Keyboard Focus Indication */}
      <WireframeSection
        title="۶. نشانگر فوکوس صفحه‌کلید (Keyboard Focus Indicator)"
        description="کاربرانی که با Tab یا صفحه‌کلید ناوبری می‌کنند باید کادر فوکوس پررنگ را ببینند"
      >
        <WireframeCard>
          <p style={{ marginBottom: '12px' }}>
            روی دکمه یا لینک زیر فوکوس کنید یا کلید Tab را فشار دهید تا حلقه فوکوس ۳ پیکسلی با افست ۲ پیکسل دیده شود:
          </p>
          <div style={{ display: 'flex', gap: '12px', alignItems: 'center' }}>
            <WireframeButton variant="primary">عنصر در حالت فوکوس‌پذیر</WireframeButton>
            <WireframeButton variant="outline">عنصر دوم</WireframeButton>
          </div>
        </WireframeCard>
      </WireframeSection>

      {/* 7. Elderly-Friendly Principles Summary */}
      <WireframeSection title="۷. اصول اختصاصی کاربران سالمند (Elderly-Friendly Checklist)">
        <WireframeCard highlight>
          <ul style={{ paddingRight: '24px', lineHeight: '2', fontSize: 'var(--font-size-base)' }}>
            <li><strong>زبان ساده و روان:</strong> پرهیز از اصطلاحات پیچیده پزشکی انگلیسی؛ استفاده از واژگان شفاف فارسی.</li>
            <li><strong>عدم تراکم صفحه:</strong> حداقل فاصله‌گذاری ۱۶ تا ۲۴ پیکسل میان کارت‌ها و بلوک‌های محتوا.</li>
            <li><strong>تأییدیه صریح اقدامات:</strong> هر گونه تصمیم مهم پزشکی یا پیش‌نویس هوش مصنوعی نیازمند تأیید دو مرحله‌ای است.</li>
            <li><strong>امکانات پشتیبان تلفنی:</strong> درج دائمی شماره تماس پشتیبانی و دکمه کمک اضطراری.</li>
            <li><strong>چیدمان تک‌ستونه در موبایل:</strong> عدم اسکرول افقی و دسترسی آسان شست به منوهای پایینی صفحه.</li>
          </ul>
        </WireframeCard>
      </WireframeSection>
    </div>
  );
}
