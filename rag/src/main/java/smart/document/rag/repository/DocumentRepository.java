package smart.document.rag.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import smart.document.rag.entity.Document;

public interface DocumentRepository extends JpaRepository<Document, Long> {

}
