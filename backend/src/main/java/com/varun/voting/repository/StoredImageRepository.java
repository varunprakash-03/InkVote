package com.varun.voting.repository;

import com.varun.voting.model.StoredImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface StoredImageRepository extends JpaRepository<StoredImage, UUID> {
}
