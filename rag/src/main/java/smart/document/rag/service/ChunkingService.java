package smart.document.rag.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

@Service
public class ChunkingService {

    public List<String> chunktext(String text, int chunksize, int chunkoverlap)
    {
        List<String> chunks = new ArrayList<>();
        if(text==null || text.isBlank() || chunksize<=0) return chunks;
        text = text.replaceAll("\\s+"," ").trim();
        int textlength = text.length();
        int start=0;
        while(start<textlength)
        {
            int end =Math.min(start + chunksize,textlength);
            String chunk = text.substring(start,end); 
            chunks.add(chunk);
            start+=(chunksize-chunkoverlap);
            if(chunksize<=chunkoverlap) break;
        }

        return chunks;
    }

}
