import { flows, hero } from "../content";
import { FlowPlayer } from "./FlowPlayer";

// STUB (flow agent replaces). Contract: export HeroFlow(), no props. Renders the phone playing
// the Hindi ride flow, its Pause/Play control and the caption, as one <figure>, no wider than
// var(--phone-w) plus nothing. The sections agent places it in the hero's second column.
export function HeroFlow() {
  return (
    <figure className="hero-flow">
      <FlowPlayer flow={flows[0]} />
      <figcaption>{hero.phoneCaption}</figcaption>
    </figure>
  );
}
