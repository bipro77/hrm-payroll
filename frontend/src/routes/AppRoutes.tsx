import { Routes, Route, Navigate } from "react-router-dom";
import EmployeePage from "../views/employees/EmployeePage";
import LoginPage from "../views/auth/LoginPage";
import ForgotPasswordPage from "../views/auth/ForgotPasswordPage";
import ResetPasswordPage from "../views/auth/ResetPasswordPage";
import ChangePasswordPage from "../views/auth/ChangePasswordPage";
import DashboardPage from "../views/dashboard/DashboardPage";
import DefaultLayout from "../layout/DefaultLayout";
import ProtectedRoute from "./ProtectedRoute";

const AppRoutes = () => {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />

      <Route
        path="/"
        element={
          <ProtectedRoute>
            <DefaultLayout />
          </ProtectedRoute>
        }
      >
        <Route index element={<Navigate to="/dashboard" replace />} />
        <Route path="dashboard" element={<DashboardPage />} />
        <Route path="employees" element={<EmployeePage />} />
        <Route path="change-password" element={<ChangePasswordPage />} />
      </Route>

      <Route path="*" element={<h1>404 Not Found</h1>} />
    </Routes>
  );
};

export default AppRoutes;
