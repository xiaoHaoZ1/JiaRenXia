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
    kicker: "家人侠 · 安卓家庭记事本",
    title: ["认全家族所有人，", "记住该惦记的事。"],
    lead: "给家人设联系提醒，记下农历生日；微信群里约好的事，转发给家人侠就能记成待办。还有一张看得懂的家庭关系图，谁该怎么称呼一查就明白。",
    download: "免费下载安卓版",
    unreleased: "查看安卓版",
    help: "查看使用指南",
    system: "Android 8.0 及以上",
    free: "免费 · 无广告 · 不用注册",
    skip: "跳过",
    scrollHint: "向下滚动，看看它长什么样",
    storyLabel: "家人侠界面",
    scenesKicker: "更多功能",
    scenes: "每天用得上的三件事",
    scenesLead: "不用学就会用：该联系谁、谁生日快到了、约好的事别忘了。",
    call: ["每周给爷爷打个电话", "选一个联系周期。到期提醒你，打完记一次，下次从这天算。", "上次联系 · 7 天前"],
    birthday: ["农历生日也记得住", "记下奶奶的农历生日，每年按当年的日期提醒，提前准备一句祝福。", "奶奶 · 农历八月十五"],
    tasks: ["微信里的事，转发就能记", "把家人发的消息转到家人侠，核对日期后保存。待办会排进家事时间线，也能设到期提醒。", "“周六陪姥姥去复查”"],
    callName: "爷爷",
    logCall: "记一次",
    birthdayName: "奶奶 · 农历生日",
    calMonth: "八月",
    calDay: "十五",
    todoText: "周六 · 陪姥姥去复查",
    shareHelp: "看看怎么转发",
    valuesKicker: "为什么放心用",
    valuesTitle: "免费、离线，资料只在自己手机里",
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
    kicker: "JiaRenXia · Android family notebook",
    title: ["Know your whole family.", "Remember what matters."],
    lead: "Set reminders to call, save lunar birthdays, and turn a WeChat family message into a to-do. The relationship graph shows how everyone is related and what to call them — all stored on your phone.",
    download: "Free Android download",
    unreleased: "View Android download",
    help: "Read the user guide",
    system: "Android 8.0 or later",
    free: "Free · No ads · No sign-up",
    skip: "Skip",
    scrollHint: "Scroll to see how it works",
    storyLabel: "JiaRenXia screens",
    scenesKicker: "More features",
    scenes: "Three things you'll use every day",
    scenesLead: "No manual needed: who to call, whose birthday is coming, and the plans you agreed on.",
    call: ["Call Grandpa every week", "Choose how often to check in. When you log a call, the next reminder is counted from that day.", "Last call · 7 days ago"],
    birthday: ["Remember lunar birthdays", "Save Grandma's lunar birthday once and get a reminder on the right day every year.", "Grandma · Lunar Aug 15"],
    tasks: ["Save a to-do from WeChat", "Share a family message to JiaRenXia, check the date, and save it. It appears on your timeline and you can get a reminder when it’s due.", "“Grandma’s visit is on Saturday”"],
    callName: "Grandpa",
    logCall: "Log call",
    birthdayName: "Grandma · Lunar birthday",
    calMonth: "Aug",
    calDay: "15",
    todoText: "Sat · Grandma's check-up",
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
    "过年见到亲戚，你是否总叫不对称呼？",
    "微信群里约好的事，转头就忘？",
  ],
  en: [
    "Do you often mean to call home, but work gets in the way?",
    "Do you keep forgetting family birthdays?",
    "Do you freeze when it’s time to greet a relative?",
    "Did the plan you made in the family group chat slip your mind?",
  ],
};

const story = {
  zh: [
    {
      key: "home",
      eyebrow: "家庭首页",
      title: "今天该惦记谁，打开就知道",
      desc: "母亲的生日、该联系谁、全家人名单，都摆在第一屏。点开一位家人，还能看到 TA 的口味、忌口和小心愿。",
      img: homeShot,
      alt: "家人侠家庭页截图：杨家 18 位家人、今日惦记和至亲列表",
    },
    {
      key: "affairs",
      eyebrow: "家事时间线",
      title: "到日子，它自然会提醒你",
      desc: "给爷爷设每周联系，记下奶奶的农历生日；微信里约好的事存进来，也会排进家事时间线，到日子提醒你。",
      img: affairsShot,
      alt: "家人侠家事页截图：联系提醒、农历生日和家事待办",
    },
    {
      key: "graph",
      eyebrow: "家庭关系图",
      title: "一大家子怎么称呼，\n一查就明白",
      desc: "父亲、母亲和配偶三边的亲戚画进同一张关系图，六种视角分开看；称呼始终相对「我」自动计算。",
      img: graphShot,
      alt: "家人侠家庭关系图截图：三代家人的称呼和关系连线",
    },
  ],
  en: [
    {
      key: "home",
      eyebrow: "Family home",
      title: "Open the app and know who to check in on",
      desc: "Mom's birthday, who to call and the whole family roster live on the first screen. Tap a person to see their food preferences, allergies and little wishes.",
      img: homeShot,
      alt: "JiaRenXia family screen showing 18 relatives, today's reminders and close family",
    },
    {
      key: "affairs",
      eyebrow: "Family timeline",
      title: "It reminds you at the right time",
      desc: "Set a weekly check-in for Grandpa, save Grandma's lunar birthday, or forward a plan from WeChat — everything lands on one timeline with reminders.",
      img: affairsShot,
      alt: "JiaRenXia timeline showing check-in reminders, lunar birthdays and to-dos",
    },
    {
      key: "graph",
      eyebrow: "Relationship graph",
      title: "Know how everyone is related — and what to call them",
      desc: "Both sides of the family and your spouse's side in one graph, with six separate views. Forms of address are calculated relative to you.",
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
          <img src="/favicon.svg" alt="" width={112} height={112} />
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
        <img src="/favicon.svg" alt="" width={84} height={84} loading="lazy" />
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
