import { useEffect, useState } from "react";
import API from "../../api/axios";
import { getApiErrorMessage } from "../../api/errors";
import {
  CAlert,
  CCard,
  CCardBody,
  CCardHeader,
  CTable,
  CTableHead,
  CTableRow,
  CTableHeaderCell,
  CTableBody,
  CTableDataCell,
  CButton,
  CFormCheck,
  CForm,
  CFormInput,
  CFormLabel,
  CFormSelect,
  CBadge,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
  CSpinner,
} from "@coreui/react";
import { CIcon } from "@coreui/icons-react";
import { cilPencil, cilTrash, cilEnvelopeClosed, cilUserFollow } from "@coreui/icons";
import "./EmployeePage.css";
import { getRole } from "../../auth/authStorage";
import type { Role } from "../../auth/types";
import PersonName from "../../components/Avatar";
import { formatDate, formatMoney } from "../../utils/format";
import CardTable from "../../components/CardTable";
import { useToast } from "../../components/toast-context";
import TableSkeleton from "../../components/TableSkeleton";
import EmptyState from "../../components/EmptyState";
import TemporaryPasswordField from "../../components/TemporaryPasswordField";
import { isAcceptablePassword } from "../../utils/password";
import ManagerSelect from "./ManagerSelect";

interface Employee {
  id: number;
  name: string;
  email: string;
  department?: string;
  designation?: string;
  salary?: number;
  joiningDate?: string;
  managerId?: number | null;
  hasAccount?: boolean;
  invitationPending?: boolean;
}

type EmployeeForm = Omit<Employee, "id" | "hasAccount" | "invitationPending">;

// A caller can only create accounts with a role strictly below their own.
const ROLES_BELOW: Record<Role, Role[]> = {
  SUPER_ADMIN: ["ADMIN", "HR_MANAGER", "EMPLOYEE"],
  ADMIN: ["HR_MANAGER", "EMPLOYEE"],
  HR_MANAGER: ["EMPLOYEE"],
  EMPLOYEE: [],
};

const emptyForm: EmployeeForm = {
  name: "",
  email: "",
  department: "",
  designation: "",
  salary: 0,
  joiningDate: "",
  managerId: null,
};

export default function EmployeePage() {
  const [employees, setEmployees] = useState<Employee[]>([]);
  const [page, setPage] = useState(0);
  const [total, setTotal] = useState(0);

  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [deletingId, setDeletingId] = useState<number | null>(null);
  const [error, setError] = useState("");
  const toast = useToast();
  const [editEmployee, setEditEmployee] = useState<Employee | null>(null);
  const [form, setForm] = useState<EmployeeForm>(emptyForm);

  const [addOpen, setAddOpen] = useState(false);
  const [createAccount, setCreateAccount] = useState(true);
  const [newRole, setNewRole] = useState<Role>("EMPLOYEE");
  const [newPassword, setNewPassword] = useState("");
  const [accountPassword, setAccountPassword] = useState("");
  const [resendingId, setResendingId] = useState<number | null>(null);
  const [warning, setWarning] = useState("");
  const [accountFor, setAccountFor] = useState<Employee | null>(null);
  const [accountRole, setAccountRole] = useState<Role>("EMPLOYEE");

  const assignableRoles = ROLES_BELOW[getRole() ?? "EMPLOYEE"];

  const [search, setSearch] = useState("");
  const [query, setQuery] = useState("");

  const size = 5;

  const loadEmployees = () => {
    setLoading(true);
    setError("");

    API.get("/employees", {
      params: {
        page,
        size,
        sortBy: "id",
        ...(query && { search: query }),
      },
    })
      .then((res) => {
        setEmployees(res.data.content);
        setTotal(res.data.totalElements);
      })
      .catch((err) => {
        console.error(err);
        setError("Failed to load employees");
      })
      .finally(() => {
        setLoading(false);
      });
  };

  useEffect(() => {
    loadEmployees();
  }, [page, query]);

  const openEditModal = (employee: Employee) => {
    setError("");
    setEditEmployee(employee);
    setForm({
      name: employee.name,
      email: employee.email,
      department: employee.department ?? "",
      designation: employee.designation ?? "",
      salary: employee.salary ?? 0,
      joiningDate: employee.joiningDate ?? "",
      managerId: employee.managerId ?? null,
    });
  };

  const closeEditModal = () => {
    setEditEmployee(null);
    setForm(emptyForm);
  };

  const updateForm = (field: keyof EmployeeForm, value: string) => {
    setForm((current) => ({
      ...current,
      [field]: field === "salary" ? Number(value) : value,
    }));
  };

  const setManager = (managerId: number | null) => setForm((current) => ({ ...current, managerId }));

  const handleUpdate = async () => {
    if (!editEmployee) {
      return;
    }

    setSaving(true);
    setError("");

    try {
      const res = await API.put(`/employees/${editEmployee.id}`, {
        ...form,
        joiningDate: form.joiningDate || undefined,
      });

      setEmployees((current) =>
        current.map((employee) =>
          employee.id === editEmployee.id ? res.data : employee
        )
      );
      toast.success("Employee updated successfully");
      closeEditModal();
    } catch (err) {
      console.error(err);
      setError(getApiErrorMessage(err, "Failed to update employee"));
    } finally {
      setSaving(false);
    }
  };

  const openAddModal = () => {
    setWarning("");
    setError("");
    setForm(emptyForm);
    setCreateAccount(true);
    setNewRole("EMPLOYEE");
    setNewPassword("");
    setAddOpen(true);
  };

  const closeAddModal = () => {
    setAddOpen(false);
    setForm(emptyForm);
    setNewPassword("");
  };

  const handleAdd = async () => {
    setSaving(true);
    setError("");
    setWarning("");

    try {
      const res = await API.post("/employees/onboard", {
        ...form,
        salary: form.salary || undefined,
        joiningDate: form.joiningDate || undefined,
        createAccount,
        role: createAccount ? newRole : undefined,
        temporaryPassword: createAccount ? newPassword : undefined,
      });

      if (res.data.accountCreated) {
        toast.success("Employee added. Give them the temporary password; they must change it when they first sign in.");
      } else {
        toast.success("Employee added (no login account).");
      }
      closeAddModal();
      loadEmployees();
    } catch (err) {
      console.error(err);
      setError(getApiErrorMessage(err, "Failed to add employee"));
    } finally {
      setSaving(false);
    }
  };

  const openAccountModal = (employee: Employee) => {
    setWarning("");
    setError("");
    setAccountRole("EMPLOYEE");
    setAccountPassword("");
    setAccountFor(employee);
  };

  const handleCreateAccount = async () => {
    if (!accountFor) {
      return;
    }

    setSaving(true);
    setError("");
    setWarning("");

    try {
      await API.post(`/employees/${accountFor.id}/account`, {
        role: accountRole,
        temporaryPassword: accountPassword,
      });

      toast.success(`Account created for ${accountFor.name}. Give them the temporary password; they must change it when they first sign in.`);
      setAccountFor(null);
      setAccountPassword("");
      loadEmployees();
    } catch (err) {
      console.error(err);
      setError(getApiErrorMessage(err, "Failed to create account"));
      setAccountFor(null);
    } finally {
      setSaving(false);
    }
  };

  const handleResend = async (employee: Employee) => {
    setResendingId(employee.id);
    setError("");
    setWarning("");

    try {
      await API.post(`/employees/${employee.id}/invitation`);
      toast.success(`Invitation sent to ${employee.email}`);
    } catch (err) {
      console.error(err);
      setError(getApiErrorMessage(err, "Failed to send invitation"));
    } finally {
      setResendingId(null);
    }
  };

  const handleDelete = async (employee: Employee) => {
    const confirmed = window.confirm(`Delete ${employee.name}?`);

    if (!confirmed) {
      return;
    }

    setDeletingId(employee.id);
    setError("");

    try {
      await API.delete(`/employees/${employee.id}`);
      toast.success("Employee deleted successfully");

      if (employees.length === 1 && page > 0) {
        setPage((current) => current - 1);
      } else {
        loadEmployees();
      }
    } catch (err) {
      console.error(err);
      setError(getApiErrorMessage(err, "Failed to delete employee"));
    } finally {
      setDeletingId(null);
    }
  };

  return (
    <>
      <CCard>
        <CCardHeader className="d-flex flex-wrap align-items-center justify-content-between gap-2">
          <strong>Employee Management</strong>
          <span className="d-flex align-items-center gap-3">
            <span className="text-nowrap">Total Employees: {total}</span>
            <CButton size="sm" color="primary" onClick={openAddModal}>
              Add employee
            </CButton>
          </span>
        </CCardHeader>

        <CCardBody>
          {warning && <CAlert color="warning">{warning}</CAlert>}
          {error && <CAlert color="danger">{error}</CAlert>}

          <CForm
            role="search"
            className="d-flex gap-2 mb-3"
            onSubmit={(event) => {
              event.preventDefault();
              setPage(0);
              setQuery(search.trim());
            }}
          >
            <CFormInput
              type="search"
              aria-label="Search employees"
              placeholder="Search by name, email or department"
              style={{ maxWidth: 360 }}
              value={search}
              onChange={(event) => setSearch(event.target.value)}
            />
            <CButton type="submit" color="primary" variant="outline">
              Search
            </CButton>
          </CForm>

          {loading && <TableSkeleton />}

          {!loading && (
            <>
              <CardTable>
                <CTable hover bordered responsive>
                  <CTableHead>
                    <CTableRow>
                      <CTableHeaderCell>ID</CTableHeaderCell>
                      <CTableHeaderCell>Name</CTableHeaderCell>
                      <CTableHeaderCell>Email</CTableHeaderCell>
                      <CTableHeaderCell>Department</CTableHeaderCell>
                      <CTableHeaderCell>Designation</CTableHeaderCell>
                      <CTableHeaderCell className="text-end">Salary</CTableHeaderCell>
                      <CTableHeaderCell>Joined</CTableHeaderCell>
                      <CTableHeaderCell>Login</CTableHeaderCell>
                      <CTableHeaderCell>Actions</CTableHeaderCell>
                    </CTableRow>
                  </CTableHead>

                  <CTableBody>
                    {employees.length === 0 && (
                      <CTableRow>
                        <CTableDataCell colSpan={9}>
                          <EmptyState
                            title={query ? `No employee matches "${query}".` : "No employees yet."}
                            hint={query ? "Try a different name, email or department." : "Add the first employee to get started."}
                            action={
                              !query && (
                                <CButton size="sm" color="primary" onClick={openAddModal}>
                                  Add employee
                                </CButton>
                              )
                            }
                          />
                        </CTableDataCell>
                      </CTableRow>
                    )}
                    {employees.map((emp) => (
                      <CTableRow key={emp.id}>
                        <CTableDataCell>{emp.id}</CTableDataCell>
                        <CTableDataCell className="text-nowrap"><PersonName name={emp.name} /></CTableDataCell>
                        <CTableDataCell>{emp.email}</CTableDataCell>
                        <CTableDataCell>{emp.department || "-"}</CTableDataCell>
                        <CTableDataCell>{emp.designation || "-"}</CTableDataCell>
                        <CTableDataCell className="text-end">{formatMoney(emp.salary)}</CTableDataCell>
                        <CTableDataCell className="text-nowrap">{formatDate(emp.joiningDate)}</CTableDataCell>
                        <CTableDataCell>
                          {!emp.hasAccount && <CBadge color="secondary">No account</CBadge>}
                          {emp.hasAccount && emp.invitationPending && (
                            <CBadge color="warning">Invited</CBadge>
                          )}
                          {emp.hasAccount && !emp.invitationPending && (
                            <CBadge color="success">Active</CBadge>
                          )}
                        </CTableDataCell>
                        <CTableDataCell>
                          <div className="d-flex align-items-center gap-2 flex-nowrap">
                            <CButton
                              size="sm"
                              color="primary"
                              className="employee-action"
                              title="Edit employee"
                              aria-label={`Edit ${emp.name}`}
                              onClick={() => openEditModal(emp)}
                            >
                              <CIcon icon={cilPencil} />
                            </CButton>
                            {!emp.hasAccount && (
                              <CButton
                                size="sm"
                                color="success"
                                className="employee-action text-white"
                                title="Create login account"
                                aria-label={`Create login account for ${emp.name}`}
                                onClick={() => openAccountModal(emp)}
                              >
                                <CIcon icon={cilUserFollow} />
                              </CButton>
                            )}
                            {emp.invitationPending && (
                              <CButton
                                size="sm"
                                color="warning"
                                className="employee-action"
                                title="Send invitation again"
                                aria-label={`Send invitation again to ${emp.name}`}
                                disabled={resendingId === emp.id}
                                onClick={() => handleResend(emp)}
                              >
                                {resendingId === emp.id ? (
                                  <CSpinner size="sm" />
                                ) : (
                                  <CIcon icon={cilEnvelopeClosed} />
                                )}
                              </CButton>
                            )}
                            <CButton
                              size="sm"
                              color="danger"
                              className="employee-action"
                              title="Delete employee"
                              aria-label={`Delete ${emp.name}`}
                              disabled={deletingId === emp.id}
                              onClick={() => handleDelete(emp)}
                            >
                              {deletingId === emp.id ? (
                                <CSpinner size="sm" />
                              ) : (
                                <CIcon icon={cilTrash} />
                              )}
                            </CButton>
                          </div>
                        </CTableDataCell>
                      </CTableRow>
                    ))}
                  </CTableBody>
                </CTable>
              </CardTable>

              <div className="d-flex justify-content-between mt-3">
                <CButton
                  color="secondary"
                  disabled={page === 0}
                  onClick={() => setPage((p) => p - 1)}
                >
                  Prev
                </CButton>

                <span>Page: {page + 1}</span>

                <CButton
                  color="secondary"
                  disabled={(page + 1) * size >= total}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                </CButton>
              </div>
            </>
          )}
        </CCardBody>
      </CCard>

      <CModal visible={addOpen} onClose={closeAddModal}>
        <CModalHeader>
          <CModalTitle>Add Employee</CModalTitle>
        </CModalHeader>
        <CModalBody>
          <div className="mb-3">
            <CFormLabel htmlFor="add-name">Name</CFormLabel>
            <CFormInput
              id="add-name"
              value={form.name}
              onChange={(event) => updateForm("name", event.target.value)}
            />
          </div>
          <div className="mb-3">
            <CFormLabel htmlFor="add-email">Email (also the login name)</CFormLabel>
            <CFormInput
              id="add-email"
              type="email"
              value={form.email}
              onChange={(event) => updateForm("email", event.target.value)}
            />
          </div>
          <div className="mb-3">
            <CFormLabel htmlFor="add-department">Department</CFormLabel>
            <CFormInput
              id="add-department"
              value={form.department}
              onChange={(event) => updateForm("department", event.target.value)}
            />
          </div>
          <div className="mb-3">
            <CFormLabel htmlFor="add-designation">Designation</CFormLabel>
            <CFormInput
              id="add-designation"
              value={form.designation}
              onChange={(event) => updateForm("designation", event.target.value)}
            />
          </div>
          <div className="mb-3">
            <CFormLabel htmlFor="add-salary">Salary</CFormLabel>
            <CFormInput
              id="add-salary"
              type="number"
              min={0}
              value={form.salary}
              onChange={(event) => updateForm("salary", event.target.value)}
            />
          </div>
          <div className="mb-3">
            <CFormLabel htmlFor="add-joining">Joining date</CFormLabel>
            <CFormInput
              id="add-joining"
              type="date"
              value={form.joiningDate}
              onChange={(event) => updateForm("joiningDate", event.target.value)}
            />
            <small className="text-body-secondary">
              Days before this date are never marked absent. Leave empty for today.
            </small>
          </div>
          <ManagerSelect id="add-manager" value={form.managerId} onChange={setManager} />

          <CFormCheck
            id="add-create-account"
            label="Create a login account with a temporary password"
            checked={createAccount}
            onChange={(event) => setCreateAccount(event.target.checked)}
          />
          {createAccount && assignableRoles.length > 1 && (
            <div className="mt-3">
              <CFormLabel htmlFor="add-role">Role</CFormLabel>
              <CFormSelect
                id="add-role"
                value={newRole}
                onChange={(event) => setNewRole(event.target.value as Role)}
              >
                {assignableRoles.slice().reverse().map((role) => (
                  <option key={role} value={role}>{role}</option>
                ))}
              </CFormSelect>
            </div>
          )}
          {createAccount && (
            <TemporaryPasswordField id="add-password" value={newPassword} onChange={setNewPassword} />
          )}
        </CModalBody>
        <CModalFooter>
          <CButton color="secondary" variant="outline" onClick={closeAddModal}>
            Cancel
          </CButton>
          <CButton
            color="primary"
            disabled={saving || !form.name.trim() || !form.email.trim()
              || (createAccount && !isAcceptablePassword(newPassword))}
            onClick={handleAdd}
          >
            {saving ? "Adding..." : "Add employee"}
          </CButton>
        </CModalFooter>
      </CModal>

      <CModal visible={Boolean(accountFor)} onClose={() => setAccountFor(null)}>
        <CModalHeader>
          <CModalTitle>Create login account</CModalTitle>
        </CModalHeader>
        <CModalBody>
          <p>
            An account will be created for <strong>{accountFor?.name}</strong> with the login name{" "}
            <strong>{accountFor?.email.toLowerCase()}</strong> and the temporary password you set below.
          </p>
          {assignableRoles.length > 1 && (
            <div>
              <CFormLabel htmlFor="account-role">Role</CFormLabel>
              <CFormSelect
                id="account-role"
                value={accountRole}
                onChange={(event) => setAccountRole(event.target.value as Role)}
              >
                {assignableRoles.slice().reverse().map((role) => (
                  <option key={role} value={role}>{role}</option>
                ))}
              </CFormSelect>
            </div>
          )}
          <TemporaryPasswordField id="account-password" value={accountPassword} onChange={setAccountPassword} />
        </CModalBody>
        <CModalFooter>
          <CButton color="secondary" variant="outline" onClick={() => setAccountFor(null)}>
            Cancel
          </CButton>
          <CButton color="primary" disabled={saving || !isAcceptablePassword(accountPassword)} onClick={handleCreateAccount}>
            {saving ? "Creating..." : "Create account"}
          </CButton>
        </CModalFooter>
      </CModal>

      <CModal visible={Boolean(editEmployee)} onClose={closeEditModal}>
        <CModalHeader>
          <CModalTitle>Edit Employee</CModalTitle>
        </CModalHeader>
        <CModalBody>
          <div className="mb-3">
            <CFormLabel htmlFor="employee-name">Name</CFormLabel>
            <CFormInput
              id="employee-name"
              value={form.name}
              onChange={(event) => updateForm("name", event.target.value)}
            />
          </div>

          <div className="mb-3">
            <CFormLabel htmlFor="employee-email">Email</CFormLabel>
            <CFormInput
              id="employee-email"
              type="email"
              value={form.email}
              onChange={(event) => updateForm("email", event.target.value)}
            />
          </div>

          <div className="mb-3">
            <CFormLabel htmlFor="employee-department">Department</CFormLabel>
            <CFormInput
              id="employee-department"
              value={form.department}
              onChange={(event) => updateForm("department", event.target.value)}
            />
          </div>

          <div className="mb-3">
            <CFormLabel htmlFor="employee-designation">Designation</CFormLabel>
            <CFormInput
              id="employee-designation"
              value={form.designation}
              onChange={(event) => updateForm("designation", event.target.value)}
            />
          </div>

          <div className="mb-3">
            <CFormLabel htmlFor="employee-salary">Salary</CFormLabel>
            <CFormInput
              id="employee-salary"
              type="number"
              min={0}
              value={form.salary}
              onChange={(event) => updateForm("salary", event.target.value)}
            />
          </div>
          <div className="mb-3">
            <CFormLabel htmlFor="employee-joining">Joining date</CFormLabel>
            <CFormInput
              id="employee-joining"
              type="date"
              value={form.joiningDate}
              onChange={(event) => updateForm("joiningDate", event.target.value)}
            />
            <small className="text-body-secondary">
              Days before this date are never marked absent. Leave empty for today.
            </small>
          </div>
          <ManagerSelect
            id="employee-manager"
            value={form.managerId}
            excludeId={editEmployee?.id}
            onChange={setManager}
          />
        </CModalBody>
        <CModalFooter>
          <CButton color="secondary" variant="outline" onClick={closeEditModal}>
            Cancel
          </CButton>
          <CButton color="primary" disabled={saving} onClick={handleUpdate}>
            {saving ? "Saving..." : "Save changes"}
          </CButton>
        </CModalFooter>
      </CModal>
    </>
  );
}
