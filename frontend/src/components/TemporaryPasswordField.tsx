import { useState } from "react";
import { CButton, CFormInput, CFormLabel, CInputGroup } from "@coreui/react";
import { isAcceptablePassword, PASSWORD_HINT } from "../utils/password";

interface Props {
  id: string;
  value: string;
  onChange: (value: string) => void;
}

/**
 * The first password HR gives a new account. HR passes it on outside the system, and the
 * employee has to replace it at the first sign-in, so the field says so.
 */
export default function TemporaryPasswordField({ id, value, onChange }: Props) {
  const [shown, setShown] = useState(false);
  const invalid = value.length > 0 && !isAcceptablePassword(value);

  return (
    <div className="mt-3">
      <CFormLabel htmlFor={id}>Temporary password</CFormLabel>
      <CInputGroup>
        <CFormInput
          id={id}
          type={shown ? "text" : "password"}
          autoComplete="new-password"
          maxLength={72}
          invalid={invalid}
          value={value}
          onChange={(event) => onChange(event.target.value)}
        />
        <CButton type="button" color="secondary" variant="outline" onClick={() => setShown((v) => !v)}>
          {shown ? "Hide" : "Show"}
        </CButton>
      </CInputGroup>
      <small className={invalid ? "text-danger" : "text-body-secondary"}>
        {PASSWORD_HINT} Tell the employee yourself; they must change it when they first sign in.
      </small>
    </div>
  );
}
