import { useCallback, useEffect, useRef, useState } from 'react';

/** Webcam access: attach videoRef to a <video>, then start, capture JPEG blobs and stop. */
export const useCamera = () => {
    const videoRef = useRef(null);
    const streamRef = useRef(null);
    const [active, setActive] = useState(false);

    const stop = useCallback(() => {
        streamRef.current?.getTracks().forEach((track) => track.stop());
        streamRef.current = null;
        setActive(false);
    }, []);

    // Leaving the page must switch the camera off.
    useEffect(() => stop, [stop]);

    const start = async () => {
        const stream = await navigator.mediaDevices.getUserMedia({
            video: { facingMode: 'user', width: { ideal: 1280 }, height: { ideal: 720 } },
        });
        if (!videoRef.current) {
            stream.getTracks().forEach((track) => track.stop());
            return;
        }
        streamRef.current = stream;
        videoRef.current.srcObject = stream;
        await videoRef.current.play();
        setActive(true);
    };

    const capture = async () => {
        const video = videoRef.current;
        const canvas = document.createElement('canvas');
        canvas.width = video.videoWidth;
        canvas.height = video.videoHeight;
        canvas.getContext('2d').drawImage(video, 0, 0);
        return new Promise((resolve) => { canvas.toBlob(resolve, 'image/jpeg', 0.95); });
    };

    return { videoRef, active, start, stop, capture };
};
