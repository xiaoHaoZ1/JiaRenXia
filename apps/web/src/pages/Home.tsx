import { Link } from "react-router";
import { Icon } from "../icons";
import { SITE } from "../site";
import { useLang, useTo } from "../i18n";
import { useState } from "react";
import shouhuxiaIcon from "../assets/shouhuxia-icon.png";
import "./family-home.css";

const copy = {
  zh: {
    title: ["记得联系家人，", "也记得家里的事。"],
    lead: "给家人设联系提醒，记下农历生日。微信群里约好的事，转给家人侠就能记成待办。",
    download: "免费下载安卓版",
    unreleased: "查看安卓版",
    help: "查看使用指南",
    system: "Android 8.0 及以上",
    scenes: "日常用得上的三件事",
    call: ["每周给爷爷打个电话", "选一个联系周期。到期提醒你，打完记一次，下次从这天算。", "上次联系 · 7 天前"],
    birthday: ["农历生日也记得住", "记下奶奶的农历生日，每年按当年的日期提醒，提前准备一句祝福。", "奶奶 · 农历八月十五"],
    tasks: ["微信里的事，转发就能记", "把家人发的消息转到家人侠，核对日期后保存。待办会排进家事时间线，也能设到期提醒。", "“周六陪姥姥去复查”"],
    shareHelp: "看看怎么转发",
    privacyTitle: "家庭资料留在手机里",
    privacy: "无需注册，日常使用可以离线。换手机时，用加密备份带走资料。",
    policy: "查看隐私政策",
    guardian: "独立应用 · 守护家人侠",
    guardianText: "为独居长辈设置手机久未使用提醒",
  },
  en: {
    title: ["Stay in touch.", "Keep track of family life."],
    lead: "Set reminders to call, remember lunar birthdays, and turn a message from your WeChat family group into a to-do.",
    download: "Free Android download",
    unreleased: "View Android download",
    help: "Read the user guide",
    system: "Android 8.0 or later",
    scenes: "Three ways to use it every day",
    call: ["Call Grandpa every week", "Choose how often to check in. When you log a call, the next reminder is counted from that day.", "Last call · 7 days ago"],
    birthday: ["Remember lunar birthdays", "Save Grandma's lunar birthday once and get a reminder on the right day every year.", "Grandma · Lunar Aug 15"],
    tasks: ["Save a to-do from WeChat", "Share a family message to JiaRenXia, check the date, and save it. It appears on your timeline and you can get a reminder when it’s due.", "“Grandma’s visit is on Saturday”"],
    shareHelp: "How to share a message",
    privacyTitle: "Your family records stay on your phone",
    privacy: "No account is needed and everyday features work offline. An encrypted backup lets you move your records to a new phone.",
    policy: "Read the privacy policy",
    guardian: "Separate app · FamilyGuardian",
    guardianText: "Set up inactivity alerts for a loved one who lives alone",
  },
} as const;

const family = [
  ["爷爷", "Grandpa", "今晚打个电话，问问菜园收成", "Call about the garden tonight", 22, 26, "#99dada"],
  ["奶奶", "Grandma", "农历八月十五，记得订蛋糕", "Order a cake for lunar Aug 15", 64, 14, "#ffbc91"],
  ["妈妈", "Mom", "周六回家，陪她一起包饺子", "Make dumplings together on Saturday", 84, 52, "#ffabae"],
  ["爸爸", "Dad", "周日早上，一起去钓鱼", "Go fishing on Sunday morning", 45, 72, "#acb9ff"],
  ["妹妹", "Sis", "明天下午，去车站接她", "Meet her train tomorrow afternoon", 12, 61, "#ffda82"],
] as const;

/** 用合成示例演示每位家人的提醒。 */
function Constellation() {
  const zh = useLang() === "zh";
  const [active, select] = useState(0);
  const person = family[active];
  return <div className="constellation">
    <svg viewBox="0 0 500 440" aria-hidden="true">
      {Array.from({ length: 110 }, (_, i) =>
        <circle key={i} cx={(i * 137) % 500} cy={(i * i * 41) % 430}
          r={i % 7 === 0 ? 1.8 : .8} fill="#c3ddff" opacity={.2 + i % 6 / 8} />)}
      <g fill="none" stroke="#aacbff" strokeOpacity=".32" transform="rotate(-17 250 194)">
        <ellipse cx="250" cy="194" rx="245" ry="112"/>
        <ellipse cx="250" cy="194" rx="218" ry="167" strokeDasharray="3 6"/>
        <ellipse cx="250" cy="194" rx="120" ry="90"/>
        <circle cx="250" cy="194" r="66"/>
      </g>
      {family.map(([,name,,,x,y], i) =>
        <line key={name} x1="250" y1="194" x2={5*x} y2={4.4*y}
          stroke={active === i ? "#ffbb92" : "#99caff55"} strokeWidth={active === i ? 2 : 1}/>)}
    </svg>
    <img src="/favicon.svg" alt="" />
    {family.map(([label,name,,,x,y,color], i) => {
      const hair = i < 2 ? "#eef0fc" : "#312839";
      return <button key={name} aria-pressed={i === active} onClick={() => select(i)}
        style={{left: x+"%",top: y+"%"}}>
        <svg viewBox="0 0 64 64" aria-hidden="true" style={{background:color}}>
          {i === 1 && <circle cx="33" cy="10" r="10" fill={hair}/>}
          {i === 2 && <rect x="9" y="9" width="46" height="50" rx="22" fill={hair}/>}
          {i === 4 && [11,53].map(cx => <circle key={cx} cx={cx} cy="24" r="10" fill={hair}/>)}
          <circle cx="32" cy="73" r="24" fill={["#375486","#bd4664","#f56a45","#314766","#fff"][i]}/>
          <rect x="13" y="12" width="38" height="40" rx="18" fill="#ffcea7"/>
          <path fill={hair} d={i === 0 ? "M12 32Q8 6 32 8T52 32Q43 6 23 18Z" :
            i === 4 ? "M11 31Q10 7 32 7T53 31L40 25L38 19L35 26H15Z" :
            "M11 34Q5 9 25 9Q55 1 53 34Q42 29 36 18Q27 28 11 29"}/>
          <g stroke="#443344" fill="none" strokeLinecap="round">
            <path strokeWidth="3" d="M24 33v2m16-2v2"/>
            <path strokeWidth="2" d="M28 42q4 4 8 0"/>
            {(i===0 || i===3) && <path strokeWidth="1.6" d="M30 34a6 6 0 1 1 0-.1h4a6 6 0 1 1 0 .1"/>}
          </g>
        </svg>
        {zh ? label : name}
      </button>;
    })}
    <output><b>{person[zh ? 0 : 1]}</b>{person[zh ? 2 : 3]}</output>
    <small>{zh ? "点一点头像，看看家人的提醒示例" : "Choose a face to explore sample reminders"}</small>
  </div>;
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
          <div className="orbit-label">JIARENXIA.COM</div>
          <h1 id="family-home-title">
            <span className="h1-line">{t.title[0]}</span>
            <span className="h1-line">{t.title[1]}</span>
          </h1>
          <p>{t.lead}</p>
          <div className="family-home-actions">
            <Link className="btn btn-primary" to={to("/download")}>
              {download}<Icon name="arrowRight" size={19} />
            </Link>
            <Link className="family-home-guide" to={to("/help")}>{t.help}</Link>
          </div>
          <p className="family-home-system">{t.system}</p>
        </div>
        <Constellation />
      </section>

      <section className="family-home-scenes" aria-labelledby="family-home-scenes-title">
        <h2 id="family-home-scenes-title">{t.scenes}</h2>
        <div className="family-home-scene-grid">
          {scenes.map(({ key, icon, content: [title, description, example] }) => (
            <article key={key} className={`family-home-scene family-home-scene--${key}`}>
              <div className="family-home-example">
                <Icon name={icon} size={22} />
                <span>{example}</span>
              </div>
              <h3>{title}</h3>
              <p>{description}</p>
              {key === "tasks" && (
                <a className="family-home-guide" href={to("/help#share-task")}>
                  {t.shareHelp}<Icon name="arrowRight" size={16} />
                </a>
              )}
            </article>
          ))}
        </div>
      </section>

      <section className="family-home-privacy" aria-labelledby="family-home-privacy-title">
        <span className="family-home-lock"><Icon name="lock" size={27} /></span>
        <div>
          <h2 id="family-home-privacy-title">{t.privacyTitle}</h2>
          <p>{t.privacy}</p>
        </div>
        <Link to={to("/privacy")}>{t.policy}<Icon name="arrowRight" size={16} /></Link>
      </section>

      <Link className="family-home-guardian" to={to("/shouhuxia")}>
        <img src={shouhuxiaIcon} alt="" width={44} height={44} loading="lazy" />
        <span><strong>{t.guardian}</strong><small>{t.guardianText}</small></span>
        <Icon name="arrowRight" size={18} />
      </Link>
    </div>
  );
}
