import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { CAlert, CButton, CCard, CCardBody, CCol, CForm, CFormInput, CRow, CSpinner } from "@coreui/react";
import API from "../../api/axios";
import { getApiErrorMessage } from "../../api/errors";
import { useToast } from "../../components/toast-context";
import { formatDate, formatMoney } from "../../utils/format";
import PhotoPicker from "./PhotoPicker";
import { ROLE_LABELS, type Role } from "../../auth/types";

interface Contact {
  phone: string | null;
  address: string | null;
  emergencyContactName: string | null;
  emergencyContactPhone: string | null;
}

interface Profile {
  username: string;
  email: string;
  role: string;
  employee: {
    name: string;
    department: string | null;
    designation: string | null;
    joiningDate: string | null;
    salary: number | null;
    contact: Contact;
  } | null;
}

type Form = Record<keyof Contact, string>;

const toForm = (contact: Contact): Form => ({
  phone: contact.phone ?? "",
  address: contact.address ?? "",
  emergencyContactName: contact.emergencyContactName ?? "",
  emergencyContactPhone: contact.emergencyContactPhone ?? "",
});

// Lengths match the backend's ContactDetails.
const fields: { key: keyof Contact; label: string; maxLength: number }[] = [
  { key: "phone", label: "Phone", maxLength: 20 },
  { key: "address", label: "Address", maxLength: 255 },
  { key: "emergencyContactName", label: "Emergency contact name", maxLength: 100 },
  { key: "emergencyContactPhone", label: "Emergency contact phone", maxLength: 20 },
];

function Details({ rows }: { rows: [string, string][] }) {
  return (
    <dl className="mb-0">
      {rows.map(([label, value]) => (
        <div key={label} className="row">
          <dt className="col-5 col-sm-4 text-muted fw-normal">{label}</dt>
          <dd className="col-7 col-sm-8 text-break">{value}</dd>
        </div>
      ))}
    </dl>
  );
}

/** The signed-in user's own details. Only the contact details can be changed here. */
export default function ProfilePage() {
  const toast = useToast();
  const [profile, setProfile] = useState<Profile | null>(null);
  const [form, setForm] = useState<Form | null>(null);
  const [loadError, setLoadError] = useState("");
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    let cancelled = false;
    API.get<Profile>("/profile")
      .then((res) => {
        if (cancelled) return;
        setProfile(res.data);
        if (res.data.employee) setForm(toForm(res.data.employee.contact));
      })
      .catch((err) => {
        if (!cancelled) setLoadError(getApiErrorMessage(err, "Could not load your profile."));
      });
    return () => { cancelled = true; };
  }, []);

  const save = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!form) return;
    setSaving(true);
    setError("");
    try {
      const res = await API.put<Profile>("/profile/contact", form);
      setProfile(res.data);
      if (res.data.employee) setForm(toForm(res.data.employee.contact));
      toast.success("Contact details saved");
    } catch (err) {
      setError(getApiErrorMessage(err, "Could not save. Please try again."));
    } finally {
      setSaving(false);
    }
  };

  if (loadError) return <CAlert color="danger">{loadError}</CAlert>;
  if (!profile) return <CSpinner />;

  const employee = profile.employee;

  return (
    <>
      <h4 className="mb-3">My Profile</h4>
      <CRow className="g-3">
        <CCol lg={6}>
          <CCard className="mb-3">
            <CCardBody>
              <h5>Account</h5>
              <PhotoPicker name={employee?.name ?? profile.username} />
              <Details rows={[
                ["Username", profile.username],
                ["Email", profile.email],
                ["Role", ROLE_LABELS[profile.role as Role]],
              ]} />
              <Link to="/change-password">Change password</Link>
            </CCardBody>
          </CCard>

          {employee && (
            <CCard>
              <CCardBody>
                <h5>Employment</h5>
                <Details rows={[
                  ["Name", employee.name],
                  ["Department", employee.department || "—"],
                  ["Designation", employee.designation || "—"],
                  ["Joined", formatDate(employee.joiningDate)],
                  ["Basic salary", formatMoney(employee.salary)],
                ]} />
                <small className="text-muted">Ask HR if something here is wrong.</small>
              </CCardBody>
            </CCard>
          )}
        </CCol>

        <CCol lg={6}>
          <CCard>
            <CCardBody>
              <h5>Contact details</h5>
              {!form && <p className="mb-0">Your account is not linked to an employee profile.</p>}
              {form && (
                <CForm onSubmit={save}>
                  {fields.map(({ key, label, maxLength }) => (
                    <CFormInput
                      key={key}
                      id={key}
                      label={label}
                      className="mb-2"
                      maxLength={maxLength}
                      value={form[key]}
                      onChange={(e) => setForm({ ...form, [key]: e.target.value })}
                    />
                  ))}
                  {error && <CAlert color="danger">{error}</CAlert>}
                  <CButton type="submit" color="primary" disabled={saving}>
                    {saving ? <CSpinner size="sm" /> : "Save"}
                  </CButton>
                </CForm>
              )}
            </CCardBody>
          </CCard>
        </CCol>
      </CRow>
    </>
  );
}
