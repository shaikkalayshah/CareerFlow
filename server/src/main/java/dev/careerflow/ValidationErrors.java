package dev.careerflow;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
class ValidationErrors {
 // Rejected values can contain credentials, tokens and personal information.
 @ExceptionHandler({MethodArgumentNotValidException.class,HttpMessageNotReadableException.class})
 @ResponseStatus(HttpStatus.BAD_REQUEST)
 Map<String,String> invalidInput(){return Map.of("code","INVALID_INPUT");}
}
