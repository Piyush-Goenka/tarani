import { families } from "../content";
import { FamilyPhone } from "./FamilyPhone";

// STUB (sections agent replaces). Contract: export Families(), no props; the dark band
// (section--dark) with the text column and <FamilyPhone />.
export function Families() {
  return (
    <section id="families" className="section section--dark" aria-labelledby="families-title">
      <div className="container">
        <h2 id="families-title">{families.heading}</h2>
        <FamilyPhone />
      </div>
    </section>
  );
}
