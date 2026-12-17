import { useEffect, useRef, useState } from "react";
import { CButton } from "@coreui/react";
import {
  ExternalE2EEKeyProvider,
  Room,
  RoomEvent,
  Track,
  isE2EESupported,
  type Participant,
  type RemoteTrack,
} from "livekit-client";
import E2EEWorker from "livekit-client/e2ee-worker?worker";
import type { Call } from "../../messaging/types";
import "./calls.css";

interface Props {
  call: Call;
  url: string;
  token: string;
  encryptionKey: ArrayBuffer;
  onLeave: () => void;
}

const defaultUrl = () =>
  `${window.location.protocol === "https:" ? "wss" : "ws"}://${window.location.host}/livekit`;

function Video({ track, mirrored }: { track: Track; mirrored: boolean }) {
  const ref = useRef<HTMLVideoElement>(null);
  useEffect(() => {
    const element = ref.current;
    if (!element) return;
    track.attach(element);
    return () => {
      track.detach(element);
    };
  }, [track]);
  return <video ref={ref} className={mirrored ? "mirrored" : undefined} playsInline muted />;
}

function tiles(room: Room) {
  const everyone: Participant[] = [room.localParticipant, ...room.remoteParticipants.values()];
  return everyone.flatMap((participant) => {
    const local = participant === room.localParticipant;
    const name = local ? "You" : participant.name || "Guest";
    const camera = participant.getTrackPublication(Track.Source.Camera);
    const screen = participant.getTrackPublication(Track.Source.ScreenShare);
    const result = [{
      id: participant.identity,
      label: participant.isMicrophoneEnabled ? name : `${name} (muted)`,
      track: camera && !camera.isMuted ? camera.track : undefined,
      mirrored: local,
      speaking: participant.isSpeaking,
    }];
    if (screen?.track) {
      result.push({
        id: `${participant.identity}:screen`, label: `${name} — screen`,
        track: screen.track, mirrored: false, speaking: false,
      });
    }
    return result;
  });
}

export default function CallScreen({ call, url, token, encryptionKey, onLeave }: Props) {
  const [room, setRoom] = useState<Room | null>(null);
  const [supported] = useState(() => isE2EESupported());
  const [problem, setProblem] = useState<string | null>(supported
    ? null
    : "This browser cannot encrypt calls. Please use a current Chrome, Edge, Firefox or Safari.");
  const [minimized, setMinimized] = useState(false);
  const [, setRevision] = useState(0);
  const audio = useRef<HTMLDivElement>(null);
  const leave = useRef(onLeave);

  useEffect(() => {
    leave.current = onLeave;
  }, [onLeave]);

  useEffect(() => {
    // Never fall back to an unencrypted call.
    if (!supported) return;
    const keyProvider = new ExternalE2EEKeyProvider();
    const worker = new E2EEWorker();
    const media = new Room({ adaptiveStream: true, dynacast: true, e2ee: { keyProvider, worker } });
    const container = audio.current;
    let closed = false;
    const redraw = () => setRevision((n) => n + 1);

    media
      .on(RoomEvent.ParticipantConnected, redraw)
      .on(RoomEvent.ParticipantDisconnected, redraw)
      .on(RoomEvent.TrackMuted, redraw)
      .on(RoomEvent.TrackUnmuted, redraw)
      .on(RoomEvent.LocalTrackPublished, redraw)
      .on(RoomEvent.LocalTrackUnpublished, redraw)
      .on(RoomEvent.ActiveSpeakersChanged, redraw)
      .on(RoomEvent.TrackSubscribed, (track: RemoteTrack) => {
        if (track.kind === Track.Kind.Audio) container?.appendChild(track.attach());
        redraw();
      })
      .on(RoomEvent.TrackUnsubscribed, (track: RemoteTrack) => {
        track.detach().forEach((element) => element.remove());
        redraw();
      })
      .on(RoomEvent.Disconnected, () => {
        if (!closed) leave.current();
      });

    (async () => {
      try {
        await keyProvider.setKey(encryptionKey);
        await media.setE2EEEnabled(true);
        await media.connect(url || defaultUrl(), token);
        if (closed) return;
        setRoom(media);
      } catch {
        if (!closed) setProblem("Could not connect to the call. Check your network and try again.");
        return;
      }
      try {
        await media.localParticipant.setMicrophoneEnabled(true);
        if (call.video) await media.localParticipant.setCameraEnabled(true);
      } catch {
        if (!closed) setProblem("Microphone or camera is not available. Allow access in the browser.");
      }
    })();

    return () => {
      closed = true;
      void media.disconnect().finally(() => worker.terminate());
      if (container) container.innerHTML = "";
    };
  }, [url, token, encryptionKey, call.video, supported]);

  const local = room?.localParticipant;
  const toggle = (action: () => Promise<unknown>) => () => {
    action()
      .then(() => setRevision((n) => n + 1))
      .catch(() => setProblem("The browser did not allow that."));
  };
  const canShareScreen = typeof navigator !== "undefined" && !!navigator.mediaDevices?.getDisplayMedia;

  return (
    <div className={`call-screen${minimized ? " minimized" : ""}`} role="dialog" aria-label="Call">
      <div className="call-header">
        <div>
          <div className="fw-semibold">{call.title}</div>
          <div className="small opacity-75">
            {room ? "End-to-end encrypted" : supported ? "Connecting…" : "Not connected"}
          </div>
        </div>
        <CButton color="light" size="sm" variant="outline" onClick={() => setMinimized((m) => !m)}>
          {minimized ? "Expand" : "Minimize"}
        </CButton>
      </div>

      {problem && <div className="alert alert-warning m-2 py-2 small" role="alert">{problem}</div>}

      <div className="call-grid">
        {room && tiles(room).map((tile) => (
          <div key={tile.id} className={`call-tile${tile.speaking ? " speaking" : ""}`}>
            {tile.track ? <Video track={tile.track} mirrored={tile.mirrored} /> : (
              <div className="call-initial" aria-hidden="true">{tile.label.charAt(0).toUpperCase()}</div>
            )}
            <span className="call-label">{tile.label}</span>
          </div>
        ))}
      </div>
      <div ref={audio} />

      <div className="call-controls">
        {local && (
          <>
            <CButton color="secondary" onClick={toggle(() => local.setMicrophoneEnabled(!local.isMicrophoneEnabled))}>
              {local.isMicrophoneEnabled ? "Mute" : "Unmute"}
            </CButton>
            <CButton color="secondary" onClick={toggle(() => local.setCameraEnabled(!local.isCameraEnabled))}>
              {local.isCameraEnabled ? "Camera off" : "Camera on"}
            </CButton>
            {canShareScreen && (
              <CButton color="secondary" onClick={toggle(() => local.setScreenShareEnabled(!local.isScreenShareEnabled))}>
                {local.isScreenShareEnabled ? "Stop sharing" : "Share screen"}
              </CButton>
            )}
          </>
        )}
        <CButton color="danger" className="text-white" onClick={onLeave}>
          {call.group ? "Leave" : "End call"}
        </CButton>
      </div>
    </div>
  );
}
