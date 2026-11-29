import { Fragment } from "react";
import { site } from "../content";

export function BrandedCopy({ children }: { children: string }) {
  return children.split(site.name).map((part, index) => (
    <Fragment key={index}>
      {index > 0 && <span className="product-name">{site.name}</span>}
      {part}
    </Fragment>
  ));
}
