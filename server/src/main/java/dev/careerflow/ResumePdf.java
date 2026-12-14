package dev.careerflow;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Semaphore;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class ResumePdf {
 static final int MAX_BYTES=5*1024*1024;
 record Details(int pages,String text){}
 private static final Semaphore slots=new Semaphore(2);
 private static final Set<String> FORBIDDEN=Set.of("JS","JavaScript","OpenAction","AA","Launch",
   "EmbeddedFiles","EmbeddedFile","EF","RichMedia","XFA","AcroForm","SubmitForm","ImportData","GoToR","GoToE","Movie","Sound");
 static ResponseStatusException invalid(){return new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);}
 private static void inspect(COSBase root){
  Set<COSBase> visited=Collections.newSetFromMap(new IdentityHashMap<>());
  var todo=new ArrayDeque<COSBase>();
  todo.push(root);
  while(!todo.isEmpty()){
   COSBase node=todo.pop();
   if(!visited.add(node))continue;
   if(visited.size()>100000)throw invalid();
   if(node instanceof COSObject ref){
    var value=ref.getObject();
    if(value!=null)todo.push(value);
   }else if(node instanceof COSDictionary dict){
    for(var key:dict.keySet()){
     if(FORBIDDEN.contains(key.getName()))throw invalid();
     var value=dict.getItem(key);
     if(value!=null)todo.push(value);
    }
   }else if(node instanceof COSArray array){
    for(var value:array)if(value!=null)todo.push(value);
   }else if(node instanceof COSName name&&FORBIDDEN.contains(name.getName()))throw invalid();
  }
 }
 private interface Read<T>{T apply(PDDocument doc)throws IOException;}
 private static <T>T read(byte[] bytes,Read<T> action){
  if(bytes.length<16||bytes.length>MAX_BYTES||!new String(bytes,0,5,StandardCharsets.US_ASCII).equals("%PDF-")
    ||!new String(bytes,Math.max(0,bytes.length-1024),Math.min(1024,bytes.length),StandardCharsets.ISO_8859_1).stripTrailing().endsWith("%%EOF"))throw invalid();
  if(!slots.tryAcquire())throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
  try(var doc=Loader.loadPDF(bytes)){
   if(doc.isEncrypted()||doc.getNumberOfPages()<1||doc.getNumberOfPages()>20)throw invalid();
   return action.apply(doc);
  }catch(ResponseStatusException e){throw e;}
  catch(IOException|RuntimeException|StackOverflowError e){throw invalid();}
  finally{slots.release();}
 }
 static Details validate(byte[] bytes){
  return read(bytes,doc->{
   inspect(doc.getDocument().getTrailer());
   int count=0;
   for(var page:doc.getPages()){
    float w=page.getCropBox().getWidth(),h=page.getCropBox().getHeight();
    if(++count>20||!(w>=36&&h>=36&&w<=3000&&h<=3000))throw invalid();
   }
   if(count!=doc.getNumberOfPages())throw invalid();
   var text=new StringWriter(){
    @Override public void write(String value,int off,int len){
     if(getBuffer().length()+len>300000)throw invalid();
     super.write(value,off,len);
    }
   };
   new PDFTextStripper().writeText(doc,text);
   return new Details(count,text.toString().replace("\u0000","").strip());
  });
 }
 static byte[] page(byte[] bytes,int index){
  return read(bytes,doc->{
   if(index<1||index>doc.getNumberOfPages())throw new ResponseStatusException(HttpStatus.NOT_FOUND);
   var box=doc.getPage(index-1).getCropBox();
   var renderer=new PDFRenderer(doc);
   renderer.setSubsamplingAllowed(true);
   var image=renderer.renderImage(index-1,Math.min(2f,1600f/Math.max(box.getWidth(),box.getHeight())));
   var output=new ByteArrayOutputStream();
   ImageIO.write(image,"png",output);
   return output.toByteArray();
  });
 }
}
