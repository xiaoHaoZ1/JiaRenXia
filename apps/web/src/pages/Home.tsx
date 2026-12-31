import { Link } from "react-router";
import { Icon } from "../icons";
import { SITE } from "../site";
import { useLang, useTo } from "../i18n";
import { useState } from "react";
import familyLogo from "../assets/family-logo.webp";
import shouhuxiaIcon from "../assets/shouhuxia-icon.png";
import "./family-home.css";

const copy = {
  zh: {
    kicker: "家人侠 · 献给有孝心的普通人",
    title: ["记得联系家人，", "也记得家里的事。"],
    lead: "给家人设联系提醒，记下农历生日。微信群里约好的事，转给家人侠就能记成待办。",
    download: "免费下载安卓版",
    unreleased: "查看安卓版",
    help: "查看使用指南",
    system: "Android 8.0 及以上",
    free: "免费 · 无广告 · 不用注册",
    artAlt: "穿红毛衣的准爸妈握拳打气，孕肚上有一颗小红心",
    scenes: "日常用得上的三件事",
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
    privacyTitle: "家庭资料留在手机里",
    privacy: "无需注册，日常使用可以离线。换手机时，用加密备份带走资料。",
    policy: "查看隐私政策",
    guardian: "独立应用 · 守护家人侠",
    guardianText: "为独居长辈设置手机久未使用提醒",
  },
  en: {
    kicker: "JiaRenXia · For everyone who cares about family",
    title: ["Stay in touch.", "Keep track of family life."],
    lead: "Set reminders to call, remember lunar birthdays, and turn a message from your WeChat family group into a to-do.",
    download: "Free Android download",
    unreleased: "View Android download",
    help: "Read the user guide",
    system: "Android 8.0 or later",
    free: "Free · No ads · No sign-up",
    artAlt: "Two parents-to-be in red sweaters cheering with a small heart on the belly",
    scenes: "Three ways to use it every day",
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
    privacyTitle: "Your family records stay on your phone",
    privacy: "No account is needed and everyday features work offline. An encrypted backup lets you move your records to a new phone.",
    policy: "Read the privacy policy",
    guardian: "Separate app · FamilyGuardian",
    guardianText: "Set up inactivity alerts for a loved one who lives alone",
  },
} as const;

const family = [
  {
    zh: "爷爷", en: "Grandpa", initial: "G", tone: "rose", icon: "phone", kindZh: "联系提醒", kindEn: "Check-in reminder",
    noteZh: "今晚打个电话，问问菜园收成", noteEn: "Call about the garden tonight",
  },
  {
    zh: "奶奶", en: "Grandma", initial: "G", tone: "teal", icon: "cake", kindZh: "农历生日", kindEn: "Lunar birthday",
    noteZh: "农历八月十五，记得订蛋糕", noteEn: "Order a cake for lunar Aug 15",
  },
  {
    zh: "妈妈", en: "Mom", initial: "M", tone: "gold", icon: "tasks", kindZh: "家事待办", kindEn: "Family to-do",
    noteZh: "周六回家，陪她一起包饺子", noteEn: "Make dumplings together on Saturday",
  },
  {
    zh: "爸爸", en: "Dad", initial: "D", tone: "amber", icon: "phone", kindZh: "联系提醒", kindEn: "Check-in reminder",
    noteZh: "周日早上，一起去钓鱼", noteEn: "Go fishing on Sunday morning",
  },
  {
    zh: "妹妹", en: "Sis", initial: "S", tone: "plum", icon: "tasks", kindZh: "家事待办", kindEn: "Family to-do",
    noteZh: "明天下午，去车站接她", noteEn: "Meet her train tomorrow afternoon",
  },
] as const;

/** 用合成示例演示每位家人的提醒：姓氏头像来自 App 的家庭名册。 */
function FamilyBoard() {
  const zh = useLang() === "zh";
  const [active, select] = useState(0);
  const person = family[active];
  return (
    <aside className="family-board" aria-label={zh ? "家人提醒示例" : "Sample family reminders"}>
      <header className="family-board-head">
        <img src="/favicon.svg" alt="" width={34} height={34} />
        <div>
          <strong>{zh ? "今天惦记" : "On your mind today"}</strong>
          <small>{zh ? "杨家的提醒示例" : "Sample reminders for the Yang family"}</small>
        </div>
      </header>
      <div className="family-board-people" role="group" aria-label={zh ? "选择家人" : "Choose a family member"}>
        {family.map((member, i) => (
          <button
            key={member.en}
            type="button"
            aria-pressed={i === active}
            onClick={() => select(i)}
            className={`family-board-person tone-${member.tone}`}
          >
            <span className="family-board-avatar" aria-hidden="true">{zh ? "杨" : member.initial}</span>
            <span className="family-board-name">{zh ? member.zh : member.en}</span>
          </button>
        ))}
      </div>
      <output className="family-board-note" aria-live="polite">
        <span className="family-board-kind">
          <Icon name={person.icon} size={15} />
          {zh ? person.kindZh : person.kindEn}
        </span>
        <span className="family-board-text">
          <b>{zh ? person.zh : person.en}</b>
          {zh ? person.noteZh : person.noteEn}
        </span>
      </output>
      <small className="family-board-hint">
        {zh ? "点一点头像，看看家人的提醒示例" : "Choose a face to explore sample reminders"}
      </small>
    </aside>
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
      <section className="family-home-hero" aria-labelledby="family-home-title">
        <div className="family-home-intro">
          <p className="family-home-kicker">
            <span className="family-home-seal" aria-hidden="true">家</span>
            {t.kicker}
          </p>
          <h1 id="family-home-title">
            <span className="h1-line">{t.title[0]}</span>
            <span className="h1-line h1-accent">{t.title[1]}</span>
          </h1>
          <p className="family-home-lead">{t.lead}</p>
          <div className="family-home-actions">
            <Link className="btn btn-primary family-home-download" to={to("/download")}>
              {download}<Icon name="arrowRight" size={19} />
            </Link>
            <Link className="btn family-home-guide" to={to("/help")}>{t.help}</Link>
          </div>
          <p className="family-home-meta">
            <Icon name="shield" size={16} />
            <span>{t.system}</span>
            <span className="family-home-dot" aria-hidden="true" />
            <span>{t.free}</span>
          </p>
        </div>
        <div className="family-home-stage">
          <div className="family-home-art">
            <img src={familyLogo} width={768} height={768} alt={t.artAlt} fetchPriority="high" />
          </div>
          <FamilyBoard />
        </div>
      </section>

      <section className="family-home-scenes" aria-labelledby="family-home-scenes-title">
        <h2 id="family-home-scenes-title">{t.scenes}</h2>
        <div className="family-home-scene-grid">
          {scenes.map(({ key, icon, content: [title, description, example] }) => (
            <article key={key} className={`family-home-scene family-home-scene--${key}`}>
              <div className="family-home-scene-visual">
                {key === "call" && (
                  <div className="scene-mock scene-mock--call">
                    <span className="scene-avatar tone-rose" aria-hidden="true">杨</span>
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
              <div className="family-home-scene-body">
                <h3>{title}</h3>
                <p>{description}</p>
                {key === "tasks" && (
                  <a className="family-home-more" href={to("/help#share-task")}>
                    {t.shareHelp}<Icon name="arrowRight" size={16} />
                  </a>
                )}
              </div>
            </article>
          ))}
        </div>
      </section>

      <section className="family-home-privacy" aria-labelledby="family-home-privacy-title">
        <span className="family-home-lock" aria-hidden="true"><Icon name="lock" size={26} /></span>
        <div className="family-home-privacy-copy">
          <h2 id="family-home-privacy-title">{t.privacyTitle}</h2>
          <p>{t.privacy}</p>
        </div>
        <Link className="family-home-policy" to={to("/privacy")}>
          {t.policy}<Icon name="arrowRight" size={16} />
        </Link>
      </section>

      <Link className="family-home-guardian" to={to("/shouhuxia")}>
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
