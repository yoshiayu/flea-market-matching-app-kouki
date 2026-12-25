package com.example.fleamarketsystem.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import java.io.IOException;
import java.util.Map;

@Service
public class CloudinaryService {
    private final Cloudinary cloudinary;
    public CloudinaryService(@Value("${cloudinary.cloud-name}") String cloudName,
                             @Value("${cloudinary.api-key}") String apiKey,
                             @Value("${cloudinary.api-secret}") String apiSecret) {
        cloudinary = cloudName.isBlank() || apiKey.isBlank() || apiSecret.isBlank() ? null :
                new Cloudinary(ObjectUtils.asMap("cloud_name", cloudName, "api_key", apiKey,
                        "api_secret", apiSecret, "secure", true));
    }

    public String uploadFile(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) return null;
        if (cloudinary == null) throw new IOException("Cloudinary未設定");
        if (file.getSize() > 5 * 1024 * 1024) throw new IOException("画像サイズ超過");
        // Content-Typeだけを信用せず、実際の画像形式・寸法を検査する。
        try (var input = file.getInputStream(); var image = ImageIO.createImageInputStream(input)) {
            if (image == null) throw new IOException("画像を読み取れません。");
            var readers = ImageIO.getImageReaders(image);
            if (!readers.hasNext()) throw new IOException("画像形式が不正です。");
            var reader = readers.next();
            try {
                reader.setInput(image, true, true);
                String format = reader.getFormatName();
                if (!("JPEG".equalsIgnoreCase(format) || "PNG".equalsIgnoreCase(format)) ||
                        reader.getWidth(0) > 4096 || reader.getHeight(0) > 4096) {
                    throw new IOException("JPEG/PNG（4096px以下）のみ使用できます。");
                }
            } finally { reader.dispose(); }
        }
        Map<?, ?> result = cloudinary.uploader().upload(file.getBytes(),
                ObjectUtils.asMap("resource_type", "image", "folder", "flea-market-kouki"));
        Object url = result.get("secure_url");
        if (url == null || !url.toString().startsWith("https://")) throw new IOException("画像URLを取得できません。");
        return url.toString();
    }
}
