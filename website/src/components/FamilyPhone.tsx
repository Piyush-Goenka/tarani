import { families } from "../content";
import { PhoneMockup } from "./PhoneMockup";

// STUB (flow agent replaces). Contract: export FamilyPhone(), no props. Renders the family
// member's phone (push notification plus the day's timeline). It sits on the dark band, so it
// must read well on var(--neel-900). Visual only: the Families section holds the text.
export function FamilyPhone() {
  return <PhoneMockup>{families.notification.body}</PhoneMockup>;
}
