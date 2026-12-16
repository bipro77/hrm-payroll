import { useEffect, useState } from "react";
import API from "../api/axios";
import { useProfilePhoto } from "../components/profile-photo";
import UserAvatar from "../components/UserAvatar";

/** The picture beside the username. Initials come from the person's name when there is one. */
export default function HeaderAvatar({ username }: { username: string }) {
  const photo = useProfilePhoto();
  const [name, setName] = useState(username);

  useEffect(() => {
    let cancelled = false;
    API.get<{ employee: { name: string } | null }>("/profile")
      .then((res) => {
        if (!cancelled && res.data.employee) setName(res.data.employee.name);
      })
      .catch(() => {
        // The username's initials stay.
      });
    return () => { cancelled = true; };
  }, []);

  return <UserAvatar photo={photo} name={name} size={28} />;
}
