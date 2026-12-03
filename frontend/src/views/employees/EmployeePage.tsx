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
  CTooltip,
} from "@coreui/react";
import { CIcon } from "@coreui/icons-react";
import { cilPencil, cilTrash, cilEnvelopeClosed, cilUserPlus } from "@coreui/icons";
import { getRole } from "../../auth/authStorage";
import type { Role } from "../../auth/types";

interface Employee {
  id: number;
  name: string;
  email: string;
  department?: string;
  designation?: string;
  salary?: number;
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
};

export default function EmployeePage() {
  const [employees, setEmployees] = useState<Employee[]>([]);
  const [page, setPage] = useState(0);
  const [total, setTotal] = useState(0);

  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [deletingId, setDeletingId] = useState<number | null>(null);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [editEmployee, setEditEmployee] = useState<Employee | null>(null);
  const [form, setForm] = useState<EmployeeForm>(emptyForm);

  const [addOpen, setAddOpen] = useState(false);
  const [createAccount, setCreateAccount] = useState(true);
  const [newRole, setNewRole] = useState<Role>("EMPLOYEE");
  const [resendingId, setResendingId] = useState<number | null>(null);
  const [warning, setWarning] = useState("");

  const assignableRoles = ROLES_BELOW[getRole() ?? "EMPLOYEE"];

  const size = 5;

  const loadEmployees = () => {
    setLoading(true);
    setError("");

    API.get("/employees", {
      params: {
        page,
        size,
        sortBy: "id",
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
  }, [page]);

  const openEditModal = (employee: Employee) => {
    setSuccess("");
    setError("");
    setEditEmployee(employee);
    setForm({
      name: employee.name,
      email: employee.email,
      department: employee.department ?? "",
      designation: employee.designation ?? "",
      salary: employee.salary ?? 0,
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

  const handleUpdate = async () => {
    if (!editEmployee) {
      return;
    }

    setSaving(true);
    setError("");
    setSuccess("");

    try {
      const res = await API.put(`/employees/${editEmployee.id}`, form);

      setEmployees((current) =>
        current.map((employee) =>
          employee.id === editEmployee.id ? res.data : employee
        )
      );
      setSuccess("Employee updated successfully");
      closeEditModal();
    } catch (err) {
      console.error(err);
      setError(getApiErrorMessage(err, "Failed to update employee"));
    } finally {
      setSaving(false);
    }
  };

  const openAddModal = () => {
    setSuccess("");
    setWarning("");
    setError("");
    setForm(emptyForm);
    setCreateAccount(true);
    setNewRole("EMPLOYEE");
    setAddOpen(true);
  };

  const closeAddModal = () => {
    setAddOpen(false);
    setForm(emptyForm);
  };

  const handleAdd = async () => {
    setSaving(true);
    setError("");
    setSuccess("");
    setWarning("");

    try {
      const res = await API.post("/employees/onboard", {
        ...form,
        salary: form.salary || undefined,
        createAccount,
        role: createAccount ? newRole : undefined,
      });
      const { accountCreated, invitationSent } = res.data;

      if (accountCreated && !invitationSent) {
        setWarning(
          "Employee and account created, but the invitation email could not be sent. " +
            "Use the envelope button on the row to send it again."
        );
      } else if (accountCreated) {
        setSuccess("Employee added. An invitation email was sent so they can choose a password.");
      } else {
        setSuccess("Employee added (no login account).");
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

  const handleResend = async (employee: Employee) => {
    setResendingId(employee.id);
    setError("");
    setSuccess("");
    setWarning("");

    try {
      await API.post(`/employees/${employee.id}/invitation`);
      setSuccess(`Invitation sent to ${employee.email}`);
    } catch (err) {
      console.error(err);
      setError(getApiErrorMessage(err, "Failed to send invitation"));
    } finally {
      setResendingId(null);
    }
  };

  // TODO: replace the body with your existing "Create account" logic.
  // main has no endpoint for adding a login to an existing employee yet.
  const handleCreateAccount = (employee: Employee) => {
    setSuccess("");
    setError("");
    setWarning(`Create account for ${employee.email} is not connected yet.`);
  };

  const handleDelete = async (employee: Employee) => {
    const confirmed = window.confirm(`Delete ${employee.name}?`);

    if (!confirmed) {
      return;
    }

    setDeletingId(employee.id);
    setError("");
    setSuccess("");

    try {
      await API.delete(`/employees/${employee.id}`);
      setSuccess("Employee deleted successfully");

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
        <CCardHeader className="d-flex align-items-center justify-content-between">
          <strong>Employee Management</strong>
          <span className="d-flex align-items-center gap-3">
            <span>Total Employees: {total}</span>
            <CButton size="sm" color="primary" onClick={openAddModal}>
              Add employee
            </CButton>
          </span>
        </CCardHeader>

        <CCardBody>
          {success && <CAlert color="success">{success}</CAlert>}
          {warning && <CAlert color="warning">{warning}</CAlert>}
          {error && <CAlert color="danger">{error}</CAlert>}

          {loading && <CSpinner color="primary" />}

          {!loading && (
            <>
              <CTable hover bordered responsive>
                <CTableHead>
                  <CTableRow>
                    <CTableHeaderCell>ID</CTableHeaderCell>
                    <CTableHeaderCell>Name</CTableHeaderCell>
                    <CTableHeaderCell>Email</CTableHeaderCell>
                    <CTableHeaderCell>Department</CTableHeaderCell>
                    <CTableHeaderCell>Designation</CTableHeaderCell>
                    <CTableHeaderCell>Salary</CTableHeaderCell>
                    <CTableHeaderCell>Login</CTableHeaderCell>
                    <CTableHeaderCell>Actions</CTableHeaderCell>
                  </CTableRow>
                </CTableHead>

                <CTableBody>
                  {employees.map((emp) => (
                    <CTableRow key={emp.id}>
                      <CTableDataCell>{emp.id}</CTableDataCell>
                      <CTableDataCell>{emp.name}</CTableDataCell>
                      <CTableDataCell>{emp.email}</CTableDataCell>
                      <CTableDataCell>{emp.department || "-"}</CTableDataCell>
                      <CTableDataCell>{emp.designation || "-"}</CTableDataCell>
                      <CTableDataCell>{emp.salary ?? "-"}</CTableDataCell>
                      <CTableDataCell>
                        {!emp.hasAccount && <CBadge color="secondary">No account</CBadge>}
                        {emp.hasAccount && emp.invitationPending && (
                          <CBadge color="warning">Invited</CBadge>
                        )}
                        {emp.hasAccount && !emp.invitationPending && (
                          <CBadge color="success">Active</CBadge>
                        )}
                      </CTableDataCell>
                      <CTableDataCell className="text-nowrap">
                        <div className="d-flex gap-1">
                          <CTooltip content="Edit">
                            <CButton
                              size="sm"
                              color="primary"
                              variant="ghost"
                              aria-label="Edit employee"
                              onClick={() => openEditModal(emp)}
                            >
                              <CIcon icon={cilPencil} />
                            </CButton>
                          </CTooltip>

                          {!emp.hasAccount && (
                            <CTooltip content="Create login account">
                              <CButton
                                size="sm"
                                color="success"
                                variant="ghost"
                                aria-label="Create login account"
                                onClick={() => handleCreateAccount(emp)}
                              >
                                <CIcon icon={cilUserPlus} />
                              </CButton>
                            </CTooltip>
                          )}

                          {emp.invitationPending && (
                            <CTooltip content="Send invitation again">
                              <CButton
                                size="sm"
                                color="warning"
                                variant="ghost"
                                aria-label="Send invitation again"
                                disabled={resendingId === emp.id}
                                onClick={() => handleResend(emp)}
                              >
                                {resendingId === emp.id ? (
                                  <CSpinner size="sm" />
                                ) : (
                                  <CIcon icon={cilEnvelopeClosed} />
                                )}
                              </CButton>
                            </CTooltip>
                          )}

                          <CTooltip content="Delete">
                            <CButton
                              size="sm"
                              color="danger"
                              variant="ghost"
                              aria-label="Delete employee"
                              disabled={deletingId === emp.id}
                              onClick={() => handleDelete(emp)}
                            >
                              {deletingId === emp.id ? (
                                <CSpinner size="sm" />
                              ) : (
                                <CIcon icon={cilTrash} />
                              )}
                            </CButton>
                          </CTooltip>
                        </div>
                      </CTableDataCell>
                    </CTableRow>
                  ))}
                </CTableBody>
              </CTable>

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

          <CFormCheck
            id="add-create-account"
            label="Create a login account and email an invitation"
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
        </CModalBody>
        <CModalFooter>
          <CButton color="secondary" variant="outline" onClick={closeAddModal}>
            Cancel
          </CButton>
          <CButton
            color="primary"
            disabled={saving || !form.name.trim() || !form.email.trim()}
            onClick={handleAdd}
          >
            {saving ? "Adding..." : "Add employee"}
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

          <div>
            <CFormLabel htmlFor="employee-salary">Salary</CFormLabel>
            <CFormInput
              id="employee-salary"
              type="number"
              min={0}
              value={form.salary}
              onChange={(event) => updateForm("salary", event.target.value)}
            />
          </div>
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
