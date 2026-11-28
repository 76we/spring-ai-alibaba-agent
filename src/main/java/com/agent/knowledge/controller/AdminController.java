package com.agent.knowledge.controller;

import com.agent.knowledge.service.DocumentAdminService;
import com.agent.knowledge.service.DocumentIngestService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final DocumentIngestService ingestService;
    private final DocumentAdminService adminService;


    public AdminController(DocumentIngestService ingestService, DocumentAdminService adminService) {
        this.ingestService = ingestService;
        this.adminService = adminService;
    }

    @PostMapping("/seed")
    public Map<String,Object> seed() throws IOException{
        return Map.of("chunk",ingestService.send());
    }

    /**
     * 按文档模块替换：先按 docId 删掉旧 chunk，再把新 markdown 切分入库。
     * 请求体直接传 md 正文（text/plain），docId 走路径参数。
     **/
    @PostMapping("/doc/{docId}")
    public Map<String,Object> updateDoc(@PathVariable String docId, @RequestBody String markdown){
        return Map.of("docId", docId, "chunk", adminService.updateDoc(docId, markdown));
    }
}
