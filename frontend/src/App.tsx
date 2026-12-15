import { BrowserRouter } from "react-router-dom";
import AppRoutes from "./routes/AppRoutes";
import AuthInitializer from "./auth/AuthInitializer";
import ToastProvider from "./components/ToastProvider";

function App() {
  return (
    <BrowserRouter>
      <ToastProvider>
        <AuthInitializer>
          <AppRoutes />
        </AuthInitializer>
      </ToastProvider>
    </BrowserRouter>
  );
}

export default App;
