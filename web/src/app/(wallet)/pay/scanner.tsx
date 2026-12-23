"use client";

import jsQR from "jsqr";
import { Camera, ImageUp } from "lucide-react";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";

import { Button, ErrorText, Field } from "@/components/ui";
import { codeFrom } from "@/lib/qr";

const NOT_PAYHUB = "Đây không phải mã QR của PayHub.";
const SCAN_EVERY_MS = 200;
const MAX_SIDE = 1200;

function read(source: CanvasImageSource, width: number, height: number): string | undefined {
  const scale = Math.min(1, MAX_SIDE / Math.max(width, height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.round(width * scale);
  canvas.height = Math.round(height * scale);
  const context = canvas.getContext("2d", { willReadFrequently: true });
  if (!context || canvas.width === 0 || canvas.height === 0) return undefined;
  context.drawImage(source, 0, 0, canvas.width, canvas.height);
  const pixels = context.getImageData(0, 0, canvas.width, canvas.height);
  return jsQR(pixels.data, pixels.width, pixels.height)?.data;
}

export function Scanner() {
  const router = useRouter();
  const video = useRef<HTMLVideoElement>(null);
  const [stream, setStream] = useState<MediaStream>();
  const [typed, setTyped] = useState("");
  const [error, setError] = useState<string>();

  const open = (text: string) => {
    const code = codeFrom(text);
    if (code) router.push(`/pay/${code}`);
    else setError(NOT_PAYHUB);
    return code !== undefined;
  };

  useEffect(() => {
    const element = video.current;
    if (!stream || !element) return;
    element.srcObject = stream;
    const timer = setInterval(() => {
      const text = read(element, element.videoWidth, element.videoHeight);
      const code = text && codeFrom(text);
      if (code) {
        clearInterval(timer);
        router.push(`/pay/${code}`);
      } else if (text) {
        setError(NOT_PAYHUB);
      }
    }, SCAN_EVERY_MS);
    return () => {
      clearInterval(timer);
      stream.getTracks().forEach((track) => track.stop());
    };
  }, [stream, router]);

  const startCamera = async () => {
    setError(undefined);
    try {
      setStream(await navigator.mediaDevices.getUserMedia({ video: { facingMode: "environment" } }));
    } catch {
      setError("Không mở được camera. Hãy cho phép trình duyệt dùng camera, hoặc chọn ảnh mã QR.");
    }
  };

  const readImage = async (file: File | undefined) => {
    if (!file) return;
    setError(undefined);
    try {
      const image = await createImageBitmap(file);
      const text = read(image, image.width, image.height);
      image.close();
      if (text) open(text);
      else setError("Không thấy mã QR trong ảnh này. Hãy chọn ảnh rõ hơn.");
    } catch {
      setError("Không đọc được tệp này. Hãy chọn một tệp ảnh.");
    }
  };

  return (
    <div className="mt-6 space-y-5">
      {stream ? (
        <video
          ref={video}
          autoPlay
          muted
          playsInline
          aria-label="Hình từ camera"
          className="aspect-square w-full rounded-2xl bg-ink object-cover"
        />
      ) : (
        <Button type="button" onClick={startCamera}>
          <Camera aria-hidden className="size-5" />
          Mở camera
        </Button>
      )}
      <label className="flex min-h-12 cursor-pointer items-center justify-center gap-2 rounded-xl border border-line bg-white font-semibold outline-offset-2 outline-lotus hover:border-muted has-focus-visible:outline-3">
        <ImageUp aria-hidden className="size-5 text-note" />
        Chọn ảnh mã QR
        <input
          type="file"
          accept="image/*"
          className="sr-only"
          onChange={(event) => {
            void readImage(event.target.files?.[0]);
            event.target.value = "";
          }}
        />
      </label>
      <form
        className="space-y-3 border-t border-line pt-5"
        onSubmit={(event) => {
          event.preventDefault();
          open(typed.toUpperCase());
        }}
      >
        <Field
          label="Hoặc nhập mã ghi dưới hình QR"
          name="code"
          autoComplete="off"
          required
          placeholder="QR…"
          value={typed}
          onChange={(event) => setTyped(event.target.value)}
        />
        <ErrorText>{error}</ErrorText>
        <Button>Tiếp tục</Button>
      </form>
    </div>
  );
}
