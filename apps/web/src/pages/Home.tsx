import { Link } from "react-router";
import { Icon } from "../icons";
import { SITE } from "../site";
import { useLang, useTo } from "../i18n";
import affairsShot from "../assets/shots/affairs.png";
import heroFamily from "../assets/photos/hero-family-1200.webp";
import heroFamilySmall from "../assets/photos/hero-family-760.webp";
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
    familyAlt: "一家三代人坐在客厅合影",
    screenshotAlt: "家人侠的家事页面，列出联系家人、农历生日和家庭待办",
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
    familyAlt: "Three generations of a family together in their living room",
    screenshotAlt: "The JiaRenXia timeline shows family check-ins, lunar birthdays, and to-dos",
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
        <div className="family-home-preview">
          <img className="family-home-photo" src={heroFamily}
            srcSet={`${heroFamilySmall} 760w, ${heroFamily} 1200w`}
            sizes="(max-width: 760px) 90vw, 600px" width={1200} height={800}
            alt={t.familyAlt} fetchPriority="high" />
          <div className="family-home-phone">
            <img src={affairsShot} width={540} height={1200} alt={t.screenshotAlt} />
          </div>
        </div>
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
