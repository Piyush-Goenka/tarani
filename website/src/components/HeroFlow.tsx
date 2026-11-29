import { flows, hero } from "../content";
import { BrandedCopy } from "./BrandedCopy";
import { FlowPlayer } from "./FlowPlayer";

export function HeroFlow() {
  return (
    <figure className="hero-flow">
      <FlowPlayer flow={flows[0]} autoPlay compact />
      <figcaption><BrandedCopy>{hero.phoneCaption}</BrandedCopy></figcaption>
    </figure>
  );
}
