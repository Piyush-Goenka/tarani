import { families } from "../content";
import { BrandedCopy } from "./BrandedCopy";
import { CoHelperMark } from "./Icons";
import { PhoneMockup } from "./PhoneMockup";

export function FamilyNotice() {
  return (
    <div className="phone-notice">
      <p className="phone-notice__meta"><CoHelperMark />{families.notification.app}<span>{families.notification.time}</span></p>
      <p><strong><BrandedCopy>{families.notification.title}</BrandedCopy></strong></p>
      <p>{families.notification.body}</p>
    </div>
  );
}

export function FamilyPhone() {
  return (
    <PhoneMockup time={families.phoneTime}>
      <div className="family-preview">
        <p className="family-preview__title">{families.phoneHeading}</p>
        <FamilyNotice />
        <p className="family-preview__day">{families.timelineHeading}</p>
        <ol className="family-preview__timeline" role="list">
          {families.timeline.map((event) => (
            <li key={event.time} className={`family-preview__item family-preview__item--${event.risk}`}>
              <time dateTime={event.time.padStart(5, "0")}>{event.time}</time>
              <div>
                <p>{event.text}</p>
                {event.note && <p className="family-preview__note">{event.note}</p>}
              </div>
            </li>
          ))}
        </ol>
        <p className="family-preview__verified"><span className="check-mark" aria-hidden="true" />{families.verifiedLabel}</p>
      </div>
    </PhoneMockup>
  );
}
