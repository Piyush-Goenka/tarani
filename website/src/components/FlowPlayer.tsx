import type { Flow } from "../types";
import { PhoneMockup } from "./PhoneMockup";

// STUB (flow agent replaces). Internal to the flow agent: HeroFlow and SeeItWork use it.
export function FlowPlayer({ flow }: { flow: Flow }) {
  return <PhoneMockup>{flow.steps[0]?.text}</PhoneMockup>;
}
