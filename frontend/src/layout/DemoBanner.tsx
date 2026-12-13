import { CAlert } from "@coreui/react";
import { getUsername } from "../auth/authStorage";
import { isDemoUser } from "../auth/demo";

export default function DemoBanner() {
  if (!isDemoUser(getUsername())) return null;

  return (
    <CAlert color="info" className="py-2" role="status">
      Demo mode: you can look around, but changes are disabled.
    </CAlert>
  );
}
