import { useEffect, useRef, useState } from "react";
import type { CSSProperties } from "react";
import { Link } from "react-router";
import { Icon } from "../icons";
import { SITE } from "../site";
import { useLang, useTo } from "../i18n";
import affairsShot from "../assets/shots/affairs.png";
import graphShot from "../assets/shots/graph.png";
import homeShot from "../assets/shots/home.png";
import shouhuxiaIcon from "../assets/shouhuxia-icon.png";
import "./family-home.css";

const copy = {
  zh: {
    kicker: "家人侠 · 家庭关怀记事本",
    title: ["该惦记的人、该办的事，", "都替你记着。"],
    lead: "给需要常联系的家人设个提醒，记下生日、纪念日和要办的家事；把爸妈的药和看诊记录存好，微信群里约好的事转给它就能记成待办。资料只存在你的手机里，不联网、不用注册。",
    download: "免费下载安卓版",
    unreleased: "查看安卓版",
    help: "查看使用指南",
    system: "Android 8.0 及以上",
    free: "免费 · 无广告 · 不用注册",
    skip: "跳过",
    scrollHint: "向下滚动，看看它长什么样",
    storyLabel: "家人侠界面",
    scenesKicker: "日常真用得上",
    scenes: "它替你记着这四件事",
    scenesLead: "从联系、生日到用药和家里的事，都是日子里真的会忘、又真的要紧的。",
    call: ["该给谁打电话，到点提醒你", "给需要常联系的家人设个周期，到点提醒你；打完记一次，下次从这天算。还能记下「回家看看」，多久没回去它都替你记着。", "上次联系 · 7 天前"],
    birthday: ["生日、纪念日和忌日，都别忘了", "农历生日、结婚领证纪念日、忌日都能记，到日子提前提醒；生日当天还能一键发祝福。", "奶奶 · 农历八月十五"],
    tasks: ["缴费、认证、约好的事，别再逾期", "医保缴费、养老金资格认证、证件换证……到期提醒，逾期置顶；微信群里约好的事，转发给家人侠就能记成待办。", "“周六陪姥姥去复查”"],
    meds: ["爸妈的药拍下来，看病时给医生看", "把正在吃的药、用量、疗程和药盒照片存进用药档案；自己按时吃的药到点响铃提醒。", "每天 1 片 · 早饭后"],
    callName: "爷爷",
    logCall: "记一次",
    birthdayName: "奶奶 · 农历生日",
    calMonth: "八月",
    calDay: "十五",
    todoText: "周六 · 陪姥姥去复查",
    medName: "我的按时吃提醒",
    medTime: "08:00",
    shareHelp: "看看怎么转发",
    valuesKicker: "为什么放心用",
    valuesTitle: "免费、离线，资料只在本机",
    values: [
      ["0", "账号", "不用注册，打开就能用"],
      ["离线", "可用", "日常功能不依赖网络"],
      ["0", "广告 · 内购", "完全免费，不收费也不放广告"],
      ["仅本机", "保存", "资料只存在你的手机里"],
    ],
    privacy: "换手机时，用加密备份带走资料。",
    policy: "查看隐私政策",
    ctaTitle: "把家里的事，交给家人侠记着",
    ctaLead: "安卓 8.0 及以上 · 免费 · 无广告 · 不用注册",
    guardian: "独立应用 · 守护家人侠",
    guardianText: "为独居长辈设置手机久未使用提醒",
  },
  en: {
    kicker: "JiaRenXia · Family care notebook",
    title: ["Calls, birthdays, meds & plans —", "all remembered for you."],
    lead: "Set reminders to call the family, save birthdays and anniversaries, keep a record of parents' medicines and turn a WeChat family message into a to-do. Everything stays on your phone — offline, no account needed.",
    download: "Free Android download",
    unreleased: "View Android download",
    help: "Read the user guide",
    system: "Android 8.0 or later",
    free: "Free · No ads · No sign-up",
    skip: "Skip",
    scrollHint: "Scroll to see how it works",
    storyLabel: "JiaRenXia screens",
    scenesKicker: "Real everyday help",
    scenes: "Four things it remembers for you",
    scenesLead: "Calling family, birthdays and anniversaries, medicines and the paperwork of family life — the things easy to forget and important to remember.",
    call: ["Get reminded when it's time to call", "Set a check-in cycle for the family you want to keep in touch with. Log a call and the next reminder starts from that day. You can also set a 'visit home' schedule.", "Last call · 7 days ago"],
    birthday: ["Never miss a birthday or anniversary", "Save lunar birthdays, wedding and registration anniversaries, and memorial days with reminders ahead of time. Send a birthday message in one tap.", "Grandma · Lunar Aug 15"],
    tasks: ["Bills, checks and plans — never overdue", "Health insurance, pension verification, ID renewals: reminded before due and overdue items stay on top. Forward a WeChat family message to save it as a to-do.", "“Grandma’s visit is on Saturday”"],
    meds: ["Keep parents' medicines on record", "Save medicine names, dosage, course and photos of the boxes. For your own scheduled doses, get an alarm at the right time.", "1 tablet · after breakfast"],
    callName: "Grandpa",
    logCall: "Log call",
    birthdayName: "Grandma · Lunar birthday",
    calMonth: "Aug",
    calDay: "15",
    todoText: "Sat · Grandma's check-up",
    medName: "My dose reminder",
    medTime: "08:00",
    shareHelp: "How to share a message",
    valuesKicker: "Why it feels safe",
    valuesTitle: "Free, offline, and stored on your phone",
    values: [
      ["0", "accounts", "Open the app and start — no sign-up"],
      ["Offline", "works", "Everyday features need no network"],
      ["0", "ads · purchases", "Completely free, no ads, no in-app purchases"],
      ["On-device", "only", "Your family records stay on your phone"],
    ],
    privacy: "An encrypted backup lets you move your records to a new phone.",
    policy: "Read the privacy policy",
    ctaTitle: "Let JiaRenXia remember for you",
    ctaLead: "Android 8.0+ · Free · No ads · No sign-up",
    guardian: "Separate app · FamilyGuardian",
    guardianText: "Set up inactivity alerts for a loved one who lives alone",
  },
} as const;

const questions = {
  zh: [
    "你是否经常想给家里打个电话，却总因为工作忙而忘掉？",
    "你是否总是忘记家里人的生日？",
    "爸妈在吃什么药、吃了多久，你是否总记不清？",
    "缴费、认证和约好的家里事，是不是总没人记着？",
  ],
  en: [
    "Do you often mean to call home, but work gets in the way?",
    "Do you keep forgetting family birthdays?",
    "Do you lose track of which medicines your parents take — or for how long?",
    "Do bills, pension checks and family plans slip through the cracks?",
  ],
};

const story = {
  zh: [
    {
      key: "home",
      eyebrow: "家人名册",
      title: "一家人的名字和生日，\n打开就看得清",
      desc: "头像、称谓和最近生日一眼看清，至亲排成两列卡片；家书主题顶部可以换上一张全家福，点一下就能打开资料或拨号。",
      img: homeShot,
      alt: "家人侠家庭页截图：顶部是家庭合影封面，下面按至亲、兄弟姐妹分组的家人名册，带头像、称谓和生日",
    },
    {
      key: "affairs",
      eyebrow: "家事时间线",
      title: "该交的、该办的、约好的，\n到日子都会提醒你",
      desc: "医保缴费、养老金资格认证、证件换证……到期提醒、逾期置顶；农历生日、纪念日和微信里约好的事也一起排进时间线。",
      img: affairsShot,
      alt: "家人侠家事页截图：医保缴费逾期提醒、联系奶奶、母亲生日和养老金资格认证",
    },
    {
      key: "graph",
      eyebrow: "家庭关系图",
      title: "家里人多了，\n谁是谁一查就清楚",
      desc: "爸妈两边和配偶那边的亲戚画进同一张关系图，六种视角分开看；该怎么称呼自动算，家里叫法不同还能自己改。",
      img: graphShot,
      alt: "家人侠家庭关系图截图：三代家人的称呼和关系连线",
    },
  ],
  en: [
    {
      key: "home",
      eyebrow: "Family roster",
      title: "Names, titles and birthdays,\nall on one screen",
      desc: "Avatars, kinship titles and upcoming birthdays at a glance, with close family in a two-column card. In the letter theme you can tap the cover to set your own family photo, then open a profile or call with one tap.",
      img: homeShot,
      alt: "JiaRenXia family screen with a family photo cover and a roster grouped into close family and siblings, showing avatars, kinship titles and birthdays",
    },
    {
      key: "affairs",
      eyebrow: "Family timeline",
      title: "Bills, checks and plans,\nall on one timeline",
      desc: "Health insurance, pension verification and ID renewals get reminders before they are due, with overdue items on top. Lunar birthdays, anniversaries and WeChat plans join the same timeline.",
      img: affairsShot,
      alt: "JiaRenXia timeline with an overdue insurance bill, a call reminder, a birthday and pension verification",
    },
    {
      key: "graph",
      eyebrow: "Relationship graph",
      title: "Big family? See who is who at a glance",
      desc: "Both sides of the family and your spouse's side in one graph, with six separate views. Forms of address are calculated relative to you, and custom family names can be saved.",
      img: graphShot,
      alt: "JiaRenXia relationship graph showing three generations and how they are connected",
    },
  ],
};

/** 开场：逐字打出的几个问题，问完再揭示产品。 */
function IntroStage() {
  const lang = useLang();
  const t = copy[lang];
  const to = useTo();
  const list = questions[lang];
  const download = SITE.apkVersion ? t.download : t.unreleased;
  const [index, setIndex] = useState(0);
  const [text, setText] = useState("");
  const [finished, setFinished] = useState(false);
  const [skipped, setSkipped] = useState(false);
  const timerRef = useRef<number | undefined>(undefined);
  const done = finished || skipped;

  useEffect(() => {
    setFinished(false);
    setSkipped(false);
    setText("");
    setIndex(0);
    const reduced = window.matchMedia?.("(prefers-reduced-motion: reduce)").matches;
    if (reduced) {
      setFinished(true);
      return;
    }
    let cancelled = false;
    let q = 0;
    let c = 0;
    const schedule = (fn: () => void, ms: number) => {
      timerRef.current = window.setTimeout(() => {
        if (!cancelled) fn();
      }, ms);
    };
    const typeNext = () => {
      const current = questions[lang][q];
      setIndex(q);
      if (c < current.length) {
        c += 1;
        setText(current.slice(0, c));
        schedule(typeNext, c < 5 ? 110 : 38 + (c % 3) * 14);
      } else {
        schedule(() => {
          q += 1;
          c = 0;
          if (q >= questions[lang].length) {
            setFinished(true);
          } else {
            setText("");
            typeNext();
          }
        }, 1200);
      }
    };
    schedule(typeNext, 500);
    return () => {
      cancelled = true;
      if (timerRef.current !== undefined) window.clearTimeout(timerRef.current);
    };
  }, [lang]);

  const skip = () => {
    if (timerRef.current !== undefined) window.clearTimeout(timerRef.current);
    setSkipped(true);
  };

  return (
    <section className={`family-intro${done ? " is-done" : ""}`} aria-label={lang === "zh" ? "开场问题" : "Opening questions"}>
      <div className="family-intro-questions" aria-hidden={done}>
        <div className="family-intro-meta">
          <span>{String(Math.min(index + 1, list.length)).padStart(2, "0")} / {String(list.length).padStart(2, "0")}</span>
          <span>{lang === "zh" ? "家人侠" : "JiaRenXia"}</span>
        </div>
        <p className="family-intro-question" aria-live="polite">
          {text}<i className="family-intro-cursor" aria-hidden="true" />
        </p>
      </div>

      <div className="family-intro-reveal" aria-hidden={!done}>
        <p className="family-intro-kicker">{t.kicker}</p>
        <div className="family-intro-icon">
          <img src="/favicon.svg?v=2" alt="" width={112} height={112} />
        </div>
        <h1 id="family-home-title">
          <span className="h1-line">{t.title[0]}</span>
          <span className="h1-line h1-accent">{t.title[1]}</span>
        </h1>
        <p className="family-intro-lead">{t.lead}</p>
        <div className="family-intro-actions">
          <Link className="btn btn-primary family-home-download" to={to("/download")}>
            {download}<Icon name="arrowRight" size={19} />
          </Link>
          <Link className="btn family-home-guide" to={to("/help")}>{t.help}</Link>
        </div>
        <p className="family-intro-facts">{t.system} · {t.free}</p>
        <p className="family-intro-scroll">{t.scrollHint}<span aria-hidden="true">↓</span></p>
      </div>

      {!done && (
        <button type="button" className="family-intro-skip" onClick={skip}>
          {t.skip}
        </button>
      )}
    </section>
  );
}

/** 随滚动切换三张真实界面：左侧文案与右侧手机一起切换。 */
function StoryScroll() {
  const lang = useLang();
  const t = copy[lang];
  const steps = story[lang];
  const ref = useRef<HTMLElement>(null);
  const [active, setActive] = useState(0);
  const [reduced, setReduced] = useState(false);

  useEffect(() => {
    const mq = window.matchMedia?.("(prefers-reduced-motion: reduce)");
    if (!mq) return;
    const apply = () => setReduced(mq.matches);
    apply();
    mq.addEventListener?.("change", apply);
    return () => mq.removeEventListener?.("change", apply);
  }, []);

  useEffect(() => {
    if (reduced) return;
    const el = ref.current;
    if (!el) return;
    let frame = 0;
    const update = () => {
      frame = 0;
      const rect = el.getBoundingClientRect();
      const total = el.offsetHeight - window.innerHeight;
      if (total <= 0) return;
      const progress = Math.min(0.999, Math.max(0, -rect.top / total));
      setActive(Math.min(steps.length - 1, Math.floor(progress * steps.length)));
    };
    const onScroll = () => {
      if (!frame) frame = window.requestAnimationFrame(update);
    };
    update();
    window.addEventListener("scroll", onScroll, { passive: true });
    window.addEventListener("resize", onScroll);
    return () => {
      if (frame) window.cancelAnimationFrame(frame);
      window.removeEventListener("scroll", onScroll);
      window.removeEventListener("resize", onScroll);
    };
  }, [reduced, steps.length]);

  if (reduced) {
    return (
      <section className="family-story family-story--static" aria-label={t.storyLabel}>
        <div className="container family-story-static-list">
          {steps.map((step) => (
            <article key={step.key} className="family-story-static-item">
              <div className="family-story-copy-block">
                <p className="family-story-eyebrow">{step.eyebrow}</p>
                <h2>{step.title}</h2>
                <p>{step.desc}</p>
              </div>
              <div className="phone family-story-phone">
                <img src={step.img} alt={step.alt} width={540} height={1199} loading="lazy" />
              </div>
            </article>
          ))}
        </div>
      </section>
    );
  }

  return (
    <section
      ref={ref}
      className="family-story"
      style={{ "--story-steps": steps.length } as CSSProperties}
      aria-label={t.storyLabel}
    >
      <div className="family-story-sticky">
        <div className="container family-story-inner">
          <div className="family-story-copy">
            {steps.map((step, i) => (
              <article key={step.key} className={`family-story-step${i === active ? " is-active" : ""}`}>
                <p className="family-story-count">
                  <span>{String(i + 1).padStart(2, "0")}</span> / {String(steps.length).padStart(2, "0")}
                </p>
                <p className="family-story-eyebrow">{step.eyebrow}</p>
                <h2>{step.title}</h2>
                <p className="family-story-desc">{step.desc}</p>
              </article>
            ))}
            <div className="family-story-bars" aria-hidden="true">
              {steps.map((step, i) => (
                <span key={step.key} className={i <= active ? "on" : ""} />
              ))}
            </div>
          </div>
          <div className="family-story-visual" aria-hidden="true">
            <div className="family-story-glow" />
            <div className="phone family-story-phone">
              {steps.map((step, i) => (
                <img
                  key={step.key}
                  src={step.img}
                  alt=""
                  width={540}
                  height={1199}
                  className={i === active ? "is-active" : ""}
                  loading={i === 0 ? "eager" : "lazy"}
                />
              ))}
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}

export default function Home() {
  const lang = useLang();
  const t = copy[lang];
  const to = useTo();
  const download = SITE.apkVersion ? t.download : t.unreleased;
  const scenes = [
    { key: "call", icon: "phone", content: t.call },
    { key: "birthday", icon: "cake", content: t.birthday },
    { key: "tasks", icon: "tasks", content: t.tasks },
    { key: "meds", icon: "med", content: t.meds },
  ] as const;

  return (
    <div className="family-home">
      <IntroStage />
      <StoryScroll />

      <section className="family-features" aria-labelledby="family-scenes-title">
        <div className="family-section-head">
          <p className="family-section-kicker">{t.scenesKicker}</p>
          <h2 id="family-scenes-title">{t.scenes}</h2>
          <p>{t.scenesLead}</p>
        </div>
        <div className="family-feature-grid">
          {scenes.map(({ key, icon, content: [title, description, example] }) => (
            <article key={key} className={`family-feature family-feature--${key}`}>
              <div className="family-feature-visual">
                {key === "call" && (
                  <div className="scene-mock scene-mock--call">
                    <span className="scene-avatar" aria-hidden="true">爷</span>
                    <span className="scene-mock-copy">
                      <strong>{t.callName}</strong>
                      <small>{example}</small>
                    </span>
                    <span className="scene-chip scene-chip--call">
                      <Icon name={icon} size={15} />{t.logCall}
                    </span>
                  </div>
                )}
                {key === "birthday" && (
                  <div className="scene-mock scene-mock--birthday">
                    <span className="scene-calendar" aria-hidden="true">
                      <span>{t.calMonth}</span>
                      <b>{t.calDay}</b>
                    </span>
                    <span className="scene-mock-copy">
                      <strong>{t.birthdayName}</strong>
                      <small>{example}</small>
                    </span>
                    <span className="scene-chip scene-chip--birthday">
                      <Icon name={icon} size={15} />
                    </span>
                  </div>
                )}
                {key === "tasks" && (
                  <div className="scene-mock scene-mock--tasks">
                    <span className="scene-bubble">{example}</span>
                    <span className="scene-arrow" aria-hidden="true"><Icon name="arrowRight" size={16} /></span>
                    <span className="scene-todo">
                      <Icon name="check" size={15} />
                      {t.todoText}
                    </span>
                  </div>
                )}
                {key === "meds" && (
                  <div className="scene-mock scene-mock--meds">
                    <span className="scene-med-icon" aria-hidden="true"><Icon name={icon} size={19} /></span>
                    <span className="scene-mock-copy">
                      <strong>{t.medName}</strong>
                      <small>{example}</small>
                    </span>
                    <span className="scene-chip scene-chip--meds">
                      <Icon name="bell" size={14} />{t.medTime}
                    </span>
                  </div>
                )}
              </div>
              <div className="family-feature-body">
                <h3>{title}</h3>
                <p>{description}</p>
                {key === "tasks" && (
                  <a className="family-more-link" href={to("/help#share-task")}>
                    {t.shareHelp}<Icon name="arrowRight" size={16} />
                  </a>
                )}
              </div>
            </article>
          ))}
        </div>
      </section>

      <section className="family-values" aria-labelledby="family-values-title">
        <div className="family-section-head">
          <p className="family-section-kicker">{t.valuesKicker}</p>
          <h2 id="family-values-title">{t.valuesTitle}</h2>
        </div>
        <dl className="family-value-grid">
          {t.values.map(([value, label, desc]) => (
            <div key={label} className="family-value">
              <dt>{value}<span>{label}</span></dt>
              <dd>{desc}</dd>
            </div>
          ))}
        </dl>
        <p className="family-values-note">
          {t.privacy}
          <Link to={to("/privacy")}>{t.policy}<Icon name="arrowRight" size={15} /></Link>
        </p>
      </section>

      <section className="family-cta" aria-labelledby="family-cta-title">
        <img src="/favicon.svg?v=2" alt="" width={84} height={84} loading="lazy" />
        <h2 id="family-cta-title">{t.ctaTitle}</h2>
        <p>{t.ctaLead}</p>
        <div className="family-cta-actions">
          <Link className="btn btn-primary family-home-download" to={to("/download")}>
            {download}<Icon name="arrowRight" size={19} />
          </Link>
          <a className="family-cta-link" href={to("/help")}>{t.help}</a>
        </div>
      </section>

      <Link className="family-guardian" to={to("/shouhuxia")}>
        <img src={shouhuxiaIcon} alt="" width={46} height={46} loading="lazy" />
        <span>
          <strong>{t.guardian}</strong>
          <small>{t.guardianText}</small>
        </span>
        <Icon name="arrowRight" size={18} />
      </Link>
    </div>
  );
}
