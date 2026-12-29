package com.smartslot.storage;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

public interface StorageService {

    record StoredFile(String storageKey, String publicUrl) {}

    StoredFile storeImage(MultipartFile file, String folder);

    Resource loadAsResource(String storageKey);

    void delete(String storageKey);
}
